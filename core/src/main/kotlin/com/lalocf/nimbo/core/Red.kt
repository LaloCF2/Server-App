package com.lalocf.nimbo.core

import java.io.*
import java.net.*
import java.util.concurrent.*
import javax.net.ssl.*

/** Encontrar la nube en la red de casa, esté en el dispositivo que esté. */
class Red(private val n: Nucleo) {
    @Volatile private var vivo = true
    private var udp: DatagramSocket? = null
    private var mdns: MulticastSocket? = null
    @Volatile var nombreLocal = ""; private set

    companion object {
        const val PUERTO_BUSCA = 48271
        private const val PREGUNTA = "NIMBO1?"

        fun direcciones(): List<Pair<String, String>> {
            val out = ArrayList<Pair<String, String>>(); val orden = HashMap<String, Int>()
            try {
                for (i in NetworkInterface.getNetworkInterfaces()) {
                    if (!i.isUp || i.isLoopback) continue
                    for (a in i.inetAddresses) if (a is Inet4Address && !a.isLinkLocalAddress) {
                        // El Wi-Fi y el cable van primero: una VPN también tiene dirección, pero nadie más la alcanza.
                        orden[a.hostAddress!!] = if (Regex("(wlan|swlan|ap|eth|en|wl|p).*").matches(i.name)) 0 else if (i.name.startsWith("tun") || i.name.startsWith("ppp")) 2 else 1
                        val b = a.address; val cg = (b[0].toInt() and 255) == 100 && (b[1].toInt() and 255) in 64..127
                        val movil = i.name.startsWith("rmnet") || i.name.startsWith("ccmni")
                        if (cg && !movil) out.add(a.hostAddress!! to "fuera") else if (a.isSiteLocalAddress && !movil) out.add(a.hostAddress!! to "casa")
                    }
                }
            } catch (_: Exception) {}
            return out.sortedBy { (if (it.second == "casa") 0 else 10) + (orden[it.first] ?: 1) }
        }

        private fun difusiones(): List<InetAddress> {
            val l = ArrayList<InetAddress>()
            try { for (i in NetworkInterface.getNetworkInterfaces()) if (i.isUp) i.interfaceAddresses.forEach { a -> a.broadcast?.let(l::add) } } catch (_: Exception) {}
            l.add(InetAddress.getByName("255.255.255.255")); l.add(InetAddress.getByName("127.0.0.1")); return l.distinct()
        }

        /** Pregunta a toda la red; contesta cada nube con su nombre y su huella. */
        fun buscar(ms: Int = 1200): List<Obj> {
            val r = LinkedHashMap<String, Obj>()
            try { DatagramSocket().use { s ->
                s.broadcast = true; s.soTimeout = 200
                val fin = System.currentTimeMillis() + ms; var otra = 0L
                val b = ByteArray(4096)
                while (System.currentTimeMillis() < fin) {
                    if (System.currentTimeMillis() > otra) { otra = System.currentTimeMillis() + 500; for (d in difusiones()) try { val q = PREGUNTA.toByteArray(); s.send(DatagramPacket(q, q.size, d, PUERTO_BUSCA)) } catch (_: IOException) {} }
                    val p = DatagramPacket(b, b.size)
                    try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
                    try { val o = Json.leerObj(String(b, 0, p.length)); if (o.num("nimbo") == 1L) { o["host"] = p.address.hostAddress; val k = o.txt("id") + o.txt("equipoId"); if (k !in r || r[k]!!.txt("host") == "127.0.0.1") r[k] = o } } catch (_: IllegalArgumentException) {}
                }
            } } catch (_: IOException) {}
            return r.values.toList()
        }

        /** Plan B para routers que bloquean la difusión: tocar la puerta de cada dirección de la red. */
        fun barrer(puerto: Int): List<String> {
            val g = Executors.newFixedThreadPool(48); val r = ConcurrentLinkedQueue<String>()
            for ((ip, t) in direcciones()) if (t == "casa") { val base = ip.substringBeforeLast('.'); for (k in 1..254) g.execute { try { Socket().use { it.connect(InetSocketAddress("$base.$k", puerto), 500) }; r.add("$base.$k") } catch (_: IOException) {} } }
            g.shutdown(); g.awaitTermination(8, TimeUnit.SECONDS); g.shutdownNow(); return r.toList()
        }
    }

    fun abrir() {
        Thread({
            while (vivo) try {
                DatagramSocket(null).use { s ->
                    udp = s; s.reuseAddress = true; s.bind(InetSocketAddress(PUERTO_BUSCA)); val b = ByteArray(256)
                    while (vivo) { val p = DatagramPacket(b, b.size); s.receive(p)
                        if (String(b, 0, p.length) == PREGUNTA && n.modo == "principal") { val r = Json.escribir(n.hola()).toByteArray(); try { s.send(DatagramPacket(r, r.size, p.socketAddress)) } catch (_: IOException) {} } }
                }
            } catch (e: IOException) { if (vivo) { try { Thread.sleep(5000) } catch (_: InterruptedException) {} } }
        }, "nimbo-aqui").apply { isDaemon = true }.start()
        Thread({ while (vivo) { try { nombres() } catch (e: Exception) { if (vivo) n.registro("nombre.local: $e") }; if (vivo) try { Thread.sleep(30_000) } catch (_: InterruptedException) {} } }, "nimbo-nombre").apply { isDaemon = true }.start()
    }

    fun cerrar() { vivo = false; try { udp?.close() } catch (_: Exception) {}; try { mdns?.close() } catch (_: Exception) {} }

    /** Contesta por "nimbo.local", así la dirección del navegador no cambia al mudar la nube. */
    private fun nombres() {
        val grupo = InetAddress.getByName("224.0.0.251")
        MulticastSocket(null as SocketAddress?).use { s ->
            s.reuseAddress = true; s.bind(InetSocketAddress(5353)); mdns = s; s.timeToLive = 255; s.soTimeout = 60_000
            var unidas = emptySet<String>()
            fun unir() { val hay = direcciones().filter { it.second == "casa" }.map { it.first }.toSet(); if (hay == unidas) return
                for (ip in hay - unidas) try { s.joinGroup(InetSocketAddress(grupo, 5353), NetworkInterface.getByInetAddress(InetAddress.getByName(ip))) } catch (_: IOException) {}; unidas = hay }
            unir(); nombreLocal = n.anfitrion()
            val b = ByteArray(9000)
            while (vivo) {
                val p = DatagramPacket(b, b.size)
                try { s.receive(p) } catch (_: SocketTimeoutException) { unir(); continue }
                unir(); nombreLocal = n.anfitrion()
                if (n.modo != "principal" || p.length < 12 || (b[2].toInt() and 0x80) != 0) continue
                val r = contestar(b, p.length, p.address) ?: continue
                val directo = p.port != 5353
                try { s.send(DatagramPacket(r, r.size, if (directo) p.address else grupo, p.port)) } catch (_: IOException) {}
            }
        }
    }

    private fun contestar(b: ByteArray, largo: Int, quien: InetAddress): ByteArray? {
        val cuantas = (b[4].toInt() and 255 shl 8) or (b[5].toInt() and 255); var i = 12
        val mio = listOf(n.anfitrion(), "local")
        repeat(minOf(cuantas, 20)) {
            val et = ArrayList<String>()
            while (i < largo) { val k = b[i].toInt() and 255; if (k == 0) { i++; break }; if (k >= 192) { i += 2; break }; if (i + 1 + k > largo) return null; et.add(String(b, i + 1, k)); i += k + 1 }
            if (i + 4 > largo) return null
            val tipo = (b[i].toInt() and 255 shl 8) or (b[i + 1].toInt() and 255); i += 4
            if (et.size == 2 && et[0].equals(mio[0], true) && et[1].equals("local", true) && (tipo == 1 || tipo == 255)) {
                val ip = mejorPara(quien) ?: return null
                val o = ByteArrayOutputStream(); val d = DataOutputStream(o)
                d.write(b, 0, 2); d.writeShort(0x8400); d.writeShort(0); d.writeShort(1); d.writeShort(0); d.writeShort(0)
                mio.forEach { d.writeByte(it.length); d.write(it.toByteArray()) }; d.writeByte(0)
                d.writeShort(1); d.writeShort(0x8001); d.writeInt(60); d.writeShort(4); d.write(ip.address)
                return o.toByteArray()
            }
        }
        return null
    }
    private fun mejorPara(q: InetAddress): InetAddress? {
        val l = direcciones().filter { it.second == "casa" }.map { it.first }; val base = (q.hostAddress ?: "").substringBeforeLast('.')
        return (l.find { it.substringBeforeLast('.') == base } ?: l.firstOrNull())?.let(InetAddress::getByName)
    }
}

/** Habla con una nube de otro dispositivo. Solo confía en el certificado con la huella guardada. */
class Remoto(val url: String, val huella: String?, val ficha: String = "") {
    @Volatile var vista: String? = null
    private val fabrica = Cripto.contextoCliente(huella) { vista = it }.socketFactory // una sola, para que las conexiones se reutilicen

    fun conexion(metodo: String, ruta: String, espera: Int = 20_000): HttpURLConnection {
        val c = URL(url + ruta).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        if (c !is HttpsURLConnection) throw IOException("La conexión debe ir cifrada")
        c.sslSocketFactory = fabrica; c.hostnameVerifier = HostnameVerifier { _, _ -> true } // la huella ya identifica a la nube
        c.requestMethod = metodo; c.connectTimeout = 4000; c.readTimeout = espera; c.instanceFollowRedirects = false; c.useCaches = false
        c.setRequestProperty("X-Nimbo", "1"); if (ficha.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $ficha")
        return c
    }

    fun pedir(metodo: String, ruta: String, cuerpo: Any? = null, espera: Int = 20_000): Obj {
        val c = conexion(metodo, ruta, espera)
        if (cuerpo != null) { c.doOutput = true; val b = Json.escribir(cuerpo).toByteArray(); c.outputStream.use { it.write(b) } }
        return leer(c)
    }

    fun mandar(ruta: String, f: File, off: Long, cuanto: Long): Obj {
        val c = conexion("POST", ruta, 60_000); c.doOutput = true; c.setFixedLengthStreamingMode(cuanto)
        RandomAccessFile(f, "r").use { a -> a.seek(off); c.outputStream.use { o -> val b = ByteArray(128 * 1024); var q = cuanto; while (q > 0) { val k = a.read(b, 0, minOf(b.size.toLong(), q).toInt()); if (k < 0) throw EOFException(); o.write(b, 0, k); q -= k } } }
        return leer(c)
    }

    private fun leer(c: HttpURLConnection): Obj {
        // En Java de escritorio, un 401 a media subida llega como excepción.
        val cod = try { c.responseCode } catch (e: HttpRetryException) { throw Falla(e.responseCode(), "La nube pide la contraseña", "entrar") }
        val t = (if (cod < 400) c.inputStream else c.errorStream)?.use { String(it.readBytes()) } ?: ""
        val o = try { Json.leerObj(t) } catch (_: Exception) { obj() }
        if (cod >= 400) throw Falla(cod, o.txt("error", "La nube contestó $cod"), o.txt("clase"))
        return o
    }

    /** Sube un archivo grande por partes y continúa si ya había algo. */
    fun subirArchivo(f: File, v: String, p: String, nombre: String, modo: String, cada: (Long) -> Unit = {}) {
        val id = Cripto.sha("$v|$p|$nombre|${f.length()}|${f.lastModified()}").take(32); val total = f.length()
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        var off = pedir("GET", "/api/subir?v=${e(v)}&id=$id").num("tengo"); var vueltas = 0
        while (true) {
            val q = minOf(8L * 1024 * 1024, total - off)
            val r = mandar("/api/subir?v=${e(v)}&p=${e(p)}&n=${e(nombre)}&id=$id&off=$off&total=$total&m=${f.lastModified()}&modo=$modo", f, off, maxOf(0, q))
            if (r.si("listo")) return
            val k = r.num("tengo"); if (k == off && ++vueltas > 3) throw IOException("La subida no avanza"); off = k; cada(off)
        }
    }
}
