package com.lalocf.nimbo.core

import java.io.*
import java.net.*
import java.util.concurrent.*
import java.util.zip.GZIPOutputStream
import javax.net.ssl.SSLContext

class Pedido(
    val metodo: String, val ruta: String, val q: Map<String, String>, val cab: Map<String, String>,
    val cuerpo: InputStream, val largo: Long, val ip: InetAddress, val seguro: Boolean, val puertoLocal: Int,
) {
    val galletas: Map<String, String> by lazy {
        (cab["cookie"] ?: "").split(';').mapNotNull { val i = it.indexOf('='); if (i < 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim() }.toMap()
    }
    val json: Obj by lazy {
        if (largo > 4_000_000) throw Falla(413, "Es demasiado grande")
        val t = String(cuerpo.readBytes())
        if (t.isBlank()) obj() else try { Json.leerObj(t) } catch (e: IllegalArgumentException) { throw Falla(400, "No entendí la petición") }
    }
    operator fun get(k: String) = q[k] ?: ""
}

/** Error que sí se le explica a la persona. */
class Falla(val codigo: Int, mensaje: String, val clase: String = "") : Exception(mensaje)

class Respuesta(val codigo: Int = 200, val tipo: String = "application/json; charset=utf-8", val cab: MutableMap<String, String> = linkedMapOf()) {
    var bytes: ByteArray? = null
    var archivo: File? = null
    var flujo: ((OutputStream) -> Unit)? = null
    /** Contenido con rangos que no es un archivo suelto: tamaño, marca y cómo escribir un pedazo. */
    var porRango: Triple<Long, String, (OutputStream, Long, Long) -> Unit>? = null
    fun con(k: String, v: String) = apply { cab[k] = v }

    companion object {
        fun json(v: Any?, codigo: Int = 200) = Respuesta(codigo).apply { bytes = Json.escribir(v).toByteArray(); cab["Cache-Control"] = "no-store" }
        fun ok() = json(obj("ok" to true))
        fun datos(b: ByteArray, tipo: String) = Respuesta(200, tipo).apply { bytes = b }
        fun archivo(f: File, tipo: String) = Respuesta(200, tipo).apply { archivo = f }
        fun flujo(tipo: String, f: (OutputStream) -> Unit) = Respuesta(200, tipo).apply { flujo = f }
    }
}

/** Servidor HTTP/1.1 hecho a la medida: sin dependencias, con rangos (video), envío por partes y TLS. */
class ServidorHttp(private val atender: (Pedido) -> Respuesta, hilos: Int, private val registro: (String) -> Unit,
    private val asomar: (Socket) -> Int? = { null }, private val sinSaludo: (String) -> Unit = {}) {
    private val puertas = CopyOnWriteArrayList<ServerSocket>()
    private val abiertas: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    /** Conexiones abiertas pero sin nada que hacer: son las primeras en irse si faltan hilos. */
    private val ociosas = ConcurrentLinkedQueue<Socket>()
    private var n = 0
    private val fabrica = ThreadFactory { r -> Thread(null, r, "nimbo-http-${n++}", 256 * 1024).apply { isDaemon = true } }
    private val grupo = ThreadPoolExecutor(4, hilos, 30, TimeUnit.SECONDS, SynchronousQueue(), fabrica).apply { allowCoreThreadTimeOut(true) }

    fun abrir(puerto: Int, tls: SSLContext?, soloLocal: Boolean = false): Int {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(if (soloLocal) InetSocketAddress(InetAddress.getByName("127.0.0.1"), puerto) else InetSocketAddress(puerto), 64)
        puertas.add(s)
        Thread({
            while (!s.isClosed) {
                val c = try { s.accept() } catch (e: IOException) { if (s.isClosed) break; Thread.sleep(100); continue }
                var k = 0
                while (true) try { grupo.execute { conexion(c, tls, s.localPort) }; break } catch (e: RejectedExecutionException) {
                    if (grupo.isShutdown || ++k > 100) { cerrar(c); break }
                    ociosas.poll()?.let(::cerrar); Thread.sleep(20)
                }
            }
        }, "nimbo-puerta-$puerto").apply { isDaemon = true }.start()
        return s.localPort
    }

    fun cerrarTodo() {
        puertas.forEach { try { it.close() } catch (_: IOException) {} }; puertas.clear()
        abiertas.forEach(::cerrar); abiertas.clear()
        grupo.shutdown()
    }

    private fun cerrar(s: Socket) { try { s.close() } catch (_: IOException) {} }

    private fun conexion(cruda: Socket, tls: SSLContext?, puerto: Int) {
        var s = cruda
        abiertas.add(cruda)
        try {
            s.soTimeout = 20_000; s.tcpNoDelay = true
            var antes: Int? = null; var cifrada = false
            if (tls != null) {
                // Los navegadores prueban https en cualquier puerto. Se mira el primer byte y se contesta en el idioma que hablen.
                val visto = asomar(s); val b = visto ?: s.getInputStream().read().also { antes = it }
                if (b < 0) return
                cifrada = b == 0x16
                if (cifrada) {
                    val t = (if (antes == null) tls.socketFactory.createSocket(s, s.inetAddress.hostAddress, s.port, true)
                        else tls.socketFactory.createSocket(s, ByteArrayInputStream(byteArrayOf(b.toByte())), true)) as javax.net.ssl.SSLSocket
                    antes = null; t.useClientMode = false
                    t.enabledProtocols = t.supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
                    try { t.startHandshake() } catch (e: javax.net.ssl.SSLException) { sinSaludo(cruda.inetAddress.hostAddress ?: ""); throw e }
                    s = t
                }
            }
            val ent = BufferedInputStream(antes?.let { SequenceInputStream(ByteArrayInputStream(byteArrayOf(it.toByte())), s.getInputStream()) } ?: s.getInputStream(), 64 * 1024)
            val sal = BufferedOutputStream(s.getOutputStream(), 64 * 1024)
            while (una(ent, sal, cruda, cifrada, puerto)) {
                if (ent.available() > 0) continue
                ociosas.add(cruda); ent.mark(1)
                val hay = try { ent.read() } finally { ociosas.remove(cruda) }
                if (hay < 0) break
                ent.reset()
            }
        } catch (_: IOException) {
        } catch (e: Throwable) { registro("Conexión: $e") }
        finally { cerrar(s); cerrar(cruda); abiertas.remove(cruda) }
    }

    private fun linea(e: InputStream): String? {
        val b = ByteArrayOutputStream(80)
        while (true) {
            val c = e.read()
            if (c < 0) return if (b.size() == 0) null else throw EOFException()
            if (c == 10) break
            if (c != 13) b.write(c)
            if (b.size() > 16_384) throw IOException("Cabecera enorme")
        }
        return String(b.toByteArray(), Charsets.UTF_8)
    }

    private fun una(ent: InputStream, sal: OutputStream, s: Socket, seguro: Boolean, puerto: Int): Boolean {
        val l = linea(ent) ?: return false
        val p = l.split(' '); if (p.size != 3) return false
        val cab = HashMap<String, String>()
        while (true) {
            val h = linea(ent) ?: return false
            if (h.isEmpty()) break
            val i = h.indexOf(':'); if (i > 0) cab[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
            if (cab.size > 100) return false
        }
        if (cab["expect"]?.lowercase() == "100-continue") { sal.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray()); sal.flush() }
        val trozos = cab["transfer-encoding"]?.lowercase()?.contains("chunked") == true
        val largo = if (trozos) -1L else cab["content-length"]?.toLongOrNull() ?: 0L
        val cuerpo: InputStream = if (trozos) Trozos(ent) else Limite(ent, largo)
        val c = p[1].indexOf('?')
        val ruta = try { dec(if (c < 0) p[1] else p[1].substring(0, c), false) } catch (e: Exception) { "/?" }
        val q = if (c < 0) emptyMap() else consulta(p[1].substring(c + 1))
        val ped = Pedido(p[0], ruta, q, cab, cuerpo, largo, s.inetAddress, seguro, puerto)
        val r = try { atender(ped) } catch (e: Falla) { Respuesta.json(obj("error" to e.message, "clase" to e.clase), e.codigo) }
        catch (e: Throwable) {
            registro("${p[0]} $ruta: $e")
            Respuesta.json(obj("error" to explicar(e)), 500)
        }
        // Si quedó cuerpo sin leer, se descarta un poco; si es mucho, mejor se cierra la conexión.
        val vaciado = try { vaciar(cuerpo) } catch (e: IOException) { false }
        val sigue = vaciado && cab["connection"]?.lowercase() != "close" && p[2] == "HTTP/1.1"
        responder(ped, r, sal, sigue)
        return sigue
    }

    private fun explicar(e: Throwable): String {
        val m = e.message ?: ""
        return when {
            m.contains("ENOSPC") || m.contains("No space left") -> "Ya no hay espacio en ese disco"
            m.contains("EROFS") || m.contains("Read-only") -> "Ese disco es de solo lectura"
            m.contains("EIO") || m.contains("Input/output") -> "El disco dejó de responder. Revisa el cable"
            m.contains("EACCES") || m.contains("Permission denied") || e is java.nio.file.AccessDeniedException -> "El sistema no deja escribir ahí"
            e is OutOfMemoryError -> "El dispositivo se quedó sin memoria"
            else -> "Algo falló: ${m.ifEmpty { e.javaClass.simpleName }}"
        }
    }

    private fun vaciar(c: InputStream): Boolean {
        val b = ByteArray(8192); var t = 0
        while (true) { val n = c.read(b); if (n < 0) return true; t += n; if (t > 1_000_000) return false }
    }

    private fun responder(p: Pedido, r: Respuesta, o: OutputStream, sigue: Boolean) {
        val h = StringBuilder(256)
        var codigo = r.codigo
        val f = r.archivo; val pr = r.porRango
        var desde = 0L; var cuantos = -1L
        var b = r.bytes
        if (f != null || pr != null) {
            val total = f?.length() ?: pr!!.first; cuantos = total
            r.cab["Accept-Ranges"] = "bytes"
            val etq = if (f != null) "\"${total.toString(36)}-${f.lastModified().toString(36)}\"" else "\"${pr!!.second}\""
            r.cab["ETag"] = etq
            if (p.cab["if-none-match"] == etq) { codigo = 304; cuantos = 0 }
            else p.cab["range"]?.let { g ->
                val m = Regex("bytes=(\\d*)-(\\d*)").matchEntire(g.trim())
                if (m != null && (m.groupValues[1] + m.groupValues[2]).isNotEmpty() && (p.cab["if-range"] ?: etq) == etq) {
                    val a = m.groupValues[1].toLongOrNull(); val z = m.groupValues[2].toLongOrNull()
                    val ini = a ?: maxOf(0L, total - (z ?: 0))
                    val fin = if (a == null) total - 1 else minOf(z ?: (total - 1), total - 1)
                    if (ini > fin || ini >= total) { codigo = 416; cuantos = 0; r.cab["Content-Range"] = "bytes */$total" }
                    else { codigo = 206; desde = ini; cuantos = fin - ini + 1; r.cab["Content-Range"] = "bytes $ini-$fin/$total" }
                }
            }
        } else if (b != null) {
            val texto = r.tipo.startsWith("text/") || r.tipo.startsWith("application/json") || r.tipo.startsWith("application/javascript")
            if (b.size > 1500 && texto && "Content-Encoding" !in r.cab && p.cab["accept-encoding"]?.contains("gzip") == true) {
                b = gzip(b); r.cab["Content-Encoding"] = "gzip"; r.cab["Vary"] = "Accept-Encoding"
            }
            cuantos = b.size.toLong()
        }
        h.append("HTTP/1.1 ").append(codigo).append(' ').append(NOMBRES[codigo] ?: "OK").append("\r\n")
        h.append("Content-Type: ").append(r.tipo).append("\r\n")
        r.cab.forEach { (k, v) -> h.append(k).append(": ").append(v.replace(Regex("[\r\n]"), " ")).append("\r\n") }
        h.append("X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n")
        val porTrozos = r.flujo != null
        if (porTrozos) h.append("Transfer-Encoding: chunked\r\n") else h.append("Content-Length: ").append(maxOf(0, cuantos)).append("\r\n")
        h.append(if (sigue) "Connection: keep-alive\r\n\r\n" else "Connection: close\r\n\r\n")
        o.write(h.toString().toByteArray(Charsets.UTF_8))
        if (p.metodo != "HEAD" && codigo != 304 && codigo != 416) when {
            f != null -> RandomAccessFile(f, "r").use { a ->
                a.seek(desde); val buf = ByteArray(128 * 1024); var q = cuantos
                while (q > 0) { val n = a.read(buf, 0, minOf(buf.size.toLong(), q).toInt()); if (n < 0) throw EOFException(); o.write(buf, 0, n); q -= n }
            }
            pr != null -> pr.third(o, desde, cuantos)
            b != null -> o.write(b)
            porTrozos -> { val t = SalidaTrozos(o); r.flujo!!(t); t.fin() }
        }
        o.flush()
    }

    private class Limite(val e: InputStream, var q: Long) : InputStream() {
        override fun read(): Int { if (q <= 0) return -1; val c = e.read(); if (c < 0) throw EOFException(); q--; return c }
        override fun read(b: ByteArray, o: Int, l: Int): Int {
            if (q <= 0) return -1
            val n = e.read(b, o, minOf(l.toLong(), q).toInt()); if (n < 0) throw EOFException("Se cortó la conexión"); q -= n; return n
        }
    }

    private inner class Trozos(val e: InputStream) : InputStream() {
        var q = 0L; var fin = false; var primero = true
        fun prep(): Boolean {
            if (fin) return false
            if (q > 0) return true
            if (!primero) linea(e); primero = false
            q = (linea(e) ?: throw EOFException()).substringBefore(';').trim().toLongOrNull(16) ?: throw IOException("Trozo inválido")
            if (q == 0L) { fin = true; while (!linea(e).isNullOrEmpty()) {}; return false }
            return true
        }
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
        override fun read(b: ByteArray, o: Int, l: Int): Int {
            if (!prep()) return -1
            val n = e.read(b, o, minOf(l.toLong(), q).toInt()); if (n < 0) throw EOFException(); q -= n; return n
        }
    }

    private class SalidaTrozos(val o: OutputStream) : OutputStream() {
        private val b = ByteArray(32 * 1024); private var n = 0
        override fun write(c: Int) { if (n == b.size) suelta(); b[n++] = c.toByte() }
        override fun write(d: ByteArray, i: Int, l: Int) {
            var a = i; var q = l
            while (q > 0) { if (n == b.size) suelta(); val k = minOf(q, b.size - n); System.arraycopy(d, a, b, n, k); n += k; a += k; q -= k }
        }
        private fun suelta() { if (n > 0) { o.write("${n.toString(16)}\r\n".toByteArray()); o.write(b, 0, n); o.write("\r\n".toByteArray()); n = 0 } }
        override fun flush() { suelta(); o.flush() }
        fun fin() { suelta(); o.write("0\r\n\r\n".toByteArray()) }
    }

    companion object {
        fun gzip(b: ByteArray): ByteArray = ByteArrayOutputStream(b.size / 3).also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
        fun dec(s: String, mas: Boolean = true): String = URLDecoder.decode(if (mas) s else s.replace("+", "%2B"), "UTF-8")
        fun consulta(s: String): Map<String, String> = s.split('&').filter { it.isNotEmpty() }.associate {
            val i = it.indexOf('=')
            try { if (i < 0) dec(it) to "" else dec(it.substring(0, i)) to dec(it.substring(i + 1)) } catch (e: IllegalArgumentException) { "" to "" }
        }
        private val NOMBRES = mapOf(200 to "OK", 204 to "No Content", 206 to "Partial Content", 301 to "Moved Permanently", 302 to "Found", 304 to "Not Modified", 400 to "Bad Request",
            401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 409 to "Conflict", 413 to "Payload Too Large", 416 to "Range Not Satisfiable",
            429 to "Too Many Requests", 500 to "Internal Server Error", 503 to "Service Unavailable", 507 to "Insufficient Storage")
    }
}
