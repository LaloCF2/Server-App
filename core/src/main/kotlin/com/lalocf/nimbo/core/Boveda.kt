package com.lalocf.nimbo.core

import java.io.*
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Bóveda: archivos cifrados con su propia clave dentro de Mi nube. Ni el nombre se ve desde fuera.
 * Cada archivo va en bloques de 64 KB con AES-256-GCM, así un video se puede adelantar sin descifrarlo entero.
 */
class Boveda(private val n: Nucleo) {
    private class Abierta(val llave: ByteArray, @Volatile var hasta: Long)
    private val abiertas = ConcurrentHashMap<String, Abierta>()
    private val dir get() = File(n.plataforma.miNube, ".boveda")
    private val DURA = 10 * 60_000L

    fun situacion(s: String): Obj {
        val hay = n.estado.leer { "boveda" in it }; val a = vigente(s)
        return obj("creada" to hay, "abierta" to (a != null), "hay" to if (a != null) lista(indice(a.llave).sortedByDescending { it.num("f") }) else null)
    }
    private fun vigente(s: String): Abierta? { val a = abiertas[s] ?: return null; val ya = System.currentTimeMillis(); if (a.hasta < ya) { abiertas.remove(s); return null }; a.hasta = ya + DURA; return a }
    private fun llave(s: String): ByteArray = vigente(s)?.llave ?: throw Falla(403, "La bóveda está cerrada", "boveda")

    private fun envolver(clave: String, llave: ByteArray): Obj { if (clave.length < 4) throw Falla(400, "La clave necesita al menos 4 caracteres"); val sal = Cripto.bytes(16)
        return obj("sal" to Cripto.b64(sal), "vueltas" to Cripto.VUELTAS, "llave" to Cripto.b64(Cripto.cifrar(Cripto.derivar(clave, sal, Cripto.VUELTAS), llave))) }
    private fun desenvolver(clave: String): ByteArray? { val b = n.estado.leer { it["boveda"]?.let { x -> @Suppress("UNCHECKED_CAST") LinkedHashMap(x as Obj) } } ?: throw Falla(404, "Todavía no creas tu bóveda")
        return try { Cripto.descifrar(Cripto.derivar(clave, Cripto.de64(b.txt("sal")), b.num("vueltas").toInt()), Cripto.de64(b.txt("llave"))) } catch (e: java.security.GeneralSecurityException) { null } }

    @Synchronized fun crear(s: String, clave: String) {
        if (n.estado.leer { "boveda" in it }) throw Falla(409, "Ya tienes una bóveda"); n.exigirEscritura()
        val k = Cripto.bytes(32); val e = envolver(clave, k); dir.mkdirs(); File(dir, ".nomedia").createNewFile(); guardar(k, ArrayList())
        n.estado.cambiar { it["boveda"] = e }; abiertas[s] = Abierta(k, System.currentTimeMillis() + DURA)
    }
    fun abrir(s: String, clave: String): Boolean { val k = desenvolver(clave) ?: return false; abiertas[s] = Abierta(k, System.currentTimeMillis() + DURA); return true }
    fun cerrar(s: String) { abiertas.remove(s) }
    fun cambiar(s: String, vieja: String, nueva: String): Boolean { val k = desenvolver(vieja) ?: return false; val e = envolver(nueva, k); n.estado.cambiar { it["boveda"] = e }; abiertas.keys.filter { it != s }.forEach { abiertas.remove(it) }; return true }

    private fun indice(k: ByteArray): MutableList<Obj> { val f = File(dir, "indice"); if (!f.isFile) return ArrayList()
        return try { Json.leerObj(String(Cripto.descifrar(k, f.readBytes()))).hijos("hay") } catch (e: Exception) { throw Falla(500, "La lista de la bóveda está dañada") } }
    private fun guardar(k: ByteArray, l: List<Obj>) { Estado.escribirSeguro(File(dir, "indice"), Cripto.cifrar(k, Json.escribir(obj("hay" to l)).toByteArray())); n.indice.tocar("nube", "/") }
    private fun item(k: ByteArray, id: String) = indice(k).find { it.txt("id") == id } ?: throw Falla(404, "Ya no está en la bóveda")

    // ---- Formato: 8 bytes al azar + bloques cifrados. El número de bloque y si es el último van firmados. ----

    private fun cifrador(modo: Int, k: ByteArray, sal: ByteArray, bloque: Int, ultimo: Boolean) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(modo, SecretKeySpec(k, "AES"), GCMParameterSpec(128, ByteBuffer.allocate(12).put(sal).putInt(bloque).array())); updateAAD(byteArrayOf(if (ultimo) 1 else 0)) }

    private fun cifrarArchivo(k: ByteArray, a: File, b: File, t: Tarea) {
        val sal = Cripto.bytes(8); val total = a.length(); val bloques = maxOf(1, ((total + B - 1) / B).toInt())
        FileOutputStream(b).use { o -> o.write(sal); DataInputStream(BufferedInputStream(FileInputStream(a), 256 * 1024)).use { e ->
            val buf = ByteArray(B)
            for (i in 0 until bloques) { t.seguir(); val q = if (i == bloques - 1) (total - i.toLong() * B).toInt() else B; e.readFully(buf, 0, q); o.write(cifrador(Cipher.ENCRYPT_MODE, k, sal, i, i == bloques - 1).doFinal(buf, 0, q)); t.hecho += q }
            if (e.read() >= 0) throw IOException("${a.name} cambió mientras se guardaba")
        }; try { o.fd.sync() } catch (_: IOException) {} }
    }

    private fun descifrarA(k: ByteArray, f: File, total: Long, desde: Long, cuantos: Long, o: OutputStream, cada: (Int) -> Unit = {}) {
        val bloques = maxOf(1, ((total + B - 1) / B).toInt())
        RandomAccessFile(f, "r").use { r ->
            val sal = ByteArray(8); r.readFully(sal); var i = (desde / B).toInt(); var salto = (desde % B).toInt(); var q = cuantos
            while (q > 0) {
                val ultimo = i == bloques - 1; val plano = if (ultimo) (total - i.toLong() * B).toInt() else B; val c = ByteArray(plano + 16)
                r.seek(8 + i.toLong() * (B + 16)); r.readFully(c); val d = cifrador(Cipher.DECRYPT_MODE, k, sal, i, ultimo).doFinal(c)
                val m = minOf((plano - salto).toLong(), q).toInt(); o.write(d, salto, m); q -= m; salto = 0; i++; cada(m)
            }
        }
    }

    fun leer(s: String, id: String): Pair<Obj, Respuesta> { val k = llave(s); val i = item(k, id); val f = File(dir, id); val t = i.num("t")
        return i to Respuesta(200, Clase.mimeSeguro(i.txt("n"))).apply { porRango = Triple(t, id) { o, d, c -> vigente(s); descifrarA(k, f, t, d, c, o) } } }
    fun mini(s: String, id: String): ByteArray? { val k = llave(s); item(k, id); val f = File(dir, "$id.min"); return if (f.isFile) Cripto.descifrar(k, f.readBytes()) else null }

    fun meter(s: String, vol: String, ps: List<String>): Tarea {
        val k = llave(s); val v = n.discos.pedir(vol); n.exigirEscritura(); if (v.soloLectura) throw Falla(403, "${v.nombre} es de solo lectura: el original no se podría quitar")
        val fs = ps.map { v.ruta(it) }.flatMap { if (it.isDirectory) it.walk().onEnter { d -> d.name != OCULTA }.filter { f -> f.isFile }.toList() else listOf(it) }.filter { it.isFile }
        if (fs.isEmpty()) throw Falla(400, "No hay archivos que guardar"); if (fs.any { it.path.startsWith(dir.path) }) throw Falla(400, "Eso ya está en la bóveda")
        return n.tareas.lanzar("Guardar en la bóveda", vol, "nube") { t ->
            t.total = fs.sumOf { it.length() } * 2; if (t.total / 2 > dir.usableSpace) throw Falla(507, "No cabe en Mi nube")
            for (f in fs) {
                t.detalle = f.name; val id = Cripto.hex(Cripto.bytes(12)); val g = File(dir, id); val total = f.length()
                try {
                    val a = java.security.MessageDigest.getInstance("SHA-256"); cifrarArchivo(k, f, g, t)
                    // Antes de borrar el original se descifra la copia y se compara entera.
                    descifrarA(k, g, total, 0, total, object : OutputStream() { override fun write(c: Int) { a.update(c.toByte()) }; override fun write(b: ByteArray, o: Int, l: Int) { a.update(b, o, l) } }) { t.hecho += it }
                    val b = java.security.MessageDigest.getInstance("SHA-256"); FileInputStream(f).use { e -> val x = ByteArray(256 * 1024); while (true) { val q = e.read(x); if (q < 0) break; b.update(x, 0, q) } }
                    if (!a.digest().contentEquals(b.digest())) throw IOException("${f.name} no se guardó bien")
                    try { n.plataforma.miniatura(f, Clase.de(f.name), 320)?.let { File(dir, "$id.min").writeBytes(Cripto.cifrar(k, it)) } } catch (_: Exception) {}
                    synchronized(this) { val l = indice(k); l.add(obj("id" to id, "n" to f.name, "t" to total, "m" to f.lastModified(), "c" to Clase.de(f.name), "f" to System.currentTimeMillis())); guardar(k, l) }
                } catch (e: Throwable) { g.delete(); File(dir, "$id.min").delete(); throw e }
                if (!f.delete()) throw Falla(500, "Se guardó ${f.name}, pero no se pudo quitar el original")
            }
            for (p in ps) { val d = v.ruta(p); if (d.isDirectory && d.walk().none { it.isFile }) d.deleteRecursively(); n.indice.tocar(vol, v.relativa(d.parentFile)) }; null
        }
    }

    fun sacar(s: String, ids: List<String>, vol: String, p: String): Tarea {
        val k = llave(s); val v = n.discos.pedir(vol); n.exigirEscritura(); if (v.soloLectura) throw Falla(403, "${v.nombre} es de solo lectura"); val d = v.ruta(p); val l = ids.map { item(k, it) }
        return n.tareas.lanzar("Sacar de la bóveda", vol, "nube") { t ->
            t.total = l.sumOf { it.num("t") }; if (t.total > v.raiz.usableSpace) throw Falla(507, "No cabe en ${v.nombre}"); d.mkdirs()
            for (i in l) { t.detalle = i.txt("n"); val tmp = File(d, ".${Cripto.ficha(6)}.nimbotmp")
                try { FileOutputStream(tmp).use { o -> descifrarA(k, File(dir, i.txt("id")), i.num("t"), 0, i.num("t"), o) { t.seguir(); t.hecho += it } }; tmp.setLastModified(i.num("m")); if (!tmp.renameTo(n.archivos.libre(d, i.txt("n")))) throw IOException("No se pudo guardar ${i.txt("n")}") } finally { tmp.delete() }
                quitar(k, listOf(i.txt("id"))) }
            n.indice.tocar(vol, v.relativa(d)); null
        }
    }
    @Synchronized private fun quitar(k: ByteArray, ids: List<String>) { val l = indice(k); if (l.removeAll { it.txt("id") in ids }) guardar(k, l); ids.forEach { if (Regex("[0-9a-f]{24}").matches(it)) { File(dir, it).delete(); File(dir, "$it.min").delete() } } }
    fun borrar(s: String, ids: List<String>) { n.exigirEscritura(); quitar(llave(s), ids) }

    companion object { private const val B = 64 * 1024 }
}
