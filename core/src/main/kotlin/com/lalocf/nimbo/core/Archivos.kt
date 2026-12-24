package com.lalocf.nimbo.core

import java.io.*
import java.nio.file.*
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.*

class Archivos(private val n: Nucleo) {

    fun lista(vol: String, p: String): Obj {
        val v = n.discos.pedir(vol); val d = v.ruta(p)
        if (!d.isDirectory) throw Falla(404, "Esa carpeta ya no existe")
        val out = lista(); val r0 = v.relativa(d).trimEnd('/')
        val colores = n.estado.leer { e -> e.hijo("colores").filterKeys { it.startsWith("$vol|") }.mapValues { it.value } }
        try {
            Files.newDirectoryStream(d.toPath()).use { s ->
                for (x in s) {
                    val nom = x.fileName.toString(); if (nom.equals(OCULTA, true)) continue
                    val a = try { Files.readAttributes(x, BasicFileAttributes::class.java) } catch (_: IOException) { continue }
                    out.add(ficha(nom, a.isDirectory, a.size(), a.lastModifiedTime().toMillis()).also { f -> if (a.isDirectory) colores["$vol|$r0/$nom"]?.let { f["k"] = it } })
                }
            }
        } catch (e: AccessDeniedException) { throw Falla(403, "El sistema no deja ver esa carpeta") }
        return obj("v" to vol, "p" to v.relativa(d), "disco" to v.nombre, "lectura" to v.soloLectura, "hay" to out)
    }

    private fun ficha(nom: String, dir: Boolean, tam: Long, m: Long) = obj("n" to nom, "d" to dir, "t" to if (dir) 0 else tam, "m" to m, "c" to if (dir) "carpeta" else Clase.de(nom))

    fun nombreBueno(s: String): String {
        val t = s.trim().trimEnd('.', ' ').replace(Regex("[\\\\/:*?\"<>|\u0000-\u001f]"), "_")
        if (t.isEmpty() || t == "." || t == ".." || t.equals(OCULTA, true)) throw Falla(400, "Ese nombre no sirve")
        if (t.toByteArray().size > 250) throw Falla(400, "Ese nombre es muy largo")
        return t
    }

    fun libre(d: File, nombre: String): File {
        var f = File(d, nombre); if (!f.exists()) return f
        val i = nombre.lastIndexOf('.').let { if (it <= 0) nombre.length else it }
        var k = 2
        while (f.exists()) f = File(d, "${nombre.substring(0, i)} (${k++})${nombre.substring(i)}")
        return f
    }

    private fun escribible(v: Volumen) { if (v.soloLectura) throw Falla(403, "${v.nombre} es de solo lectura"); n.exigirEscritura() }

    fun carpeta(vol: String, p: String, nombre: String): String {
        val v = n.discos.pedir(vol); escribible(v); val f = File(v.ruta(p), nombreBueno(nombre))
        if (f.exists()) throw Falla(409, "Ya hay algo con ese nombre")
        if (!f.mkdirs()) throw Falla(500, "No se pudo crear la carpeta")
        n.indice.tocar(vol, v.relativa(f.parentFile)); return v.relativa(f)
    }

    fun renombrar(vol: String, p: String, nombre: String): String {
        val v = n.discos.pedir(vol); escribible(v); val f = v.ruta(p); val g = File(f.parentFile, nombreBueno(nombre))
        if (f == v.raiz) throw Falla(400, "El disco se renombra desde Discos")
        if (!f.exists()) throw Falla(404, "Ese archivo ya no existe")
        if (g.name == f.name) return v.relativa(f)
        val soloMayus = g.name.equals(f.name, true)
        if (g.exists() && !soloMayus) throw Falla(409, "Ya hay algo con ese nombre")
        if (soloMayus) { val t = File(f.parentFile, ".${Cripto.ficha(4)}.tmp"); if (!f.renameTo(t) || !t.renameTo(g)) { t.renameTo(f); throw Falla(500, "No se pudo renombrar") } }
        else if (!f.renameTo(g)) throw Falla(500, "No se pudo renombrar")
        moverMarcas(vol, v.relativa(f), vol, v.relativa(g))
        n.indice.tocar(vol, v.relativa(f.parentFile)); return v.relativa(g)
    }

    /** Favoritos y recientes siguen al archivo cuando cambia de lugar. */
    private fun moverMarcas(v1: String, p1: String, v2: String, p2: String) {
        fun toca(m: Obj): Boolean { val p = m.txt("p"); return m.txt("v") == v1 && (p == p1 || p.startsWith("$p1/")) }
        val hay = n.estado.leer { e -> e.hijos("favoritos").any(::toca) || e.hijos("recientes").any(::toca) || e.hijos("albumes").any { it.hijos("hay").any(::toca) } || e.hijo("colores").keys.any { it == "$v1|$p1" || it.startsWith("$v1|$p1/") } }
        if (hay) n.estado.cambiar { e ->
            for (l in listOf(e.hijos("favoritos"), e.hijos("recientes")) + e.hijos("albumes").map { it.hijos("hay") }) l.filter(::toca).forEach { it["v"] = v2; it["p"] = p2 + it.txt("p").removePrefix(p1) }
            val c = e.hijo("colores"); for (k in c.keys.toList()) if (k == "$v1|$p1" || k.startsWith("$v1|$p1/")) c["$v2|$p2" + k.removePrefix("$v1|$p1")] = c.remove(k)
        }
    }

    // ---- Papelera: vive en cada disco, así borrar es instantáneo y viaja con él ----

    fun borrar(vol: String, ps: List<String>, definitivo: Boolean): List<String> {
        val v = n.discos.pedir(vol); escribible(v); val ids = ArrayList<String>()
        for (p in ps) {
            val f = v.ruta(p); if (f == v.raiz) throw Falla(400, "No se puede borrar el disco entero")
            if (!f.exists()) continue
            if (definitivo) { if (!f.deleteRecursively()) throw Falla(500, "No se pudo borrar ${f.name}") }
            else {
                val id = "${System.currentTimeMillis()}-${Cripto.hex(Cripto.bytes(3))}"; val d = File(v.oculta, "papelera/$id")
                if (!d.mkdirs()) throw Falla(500, "No se pudo usar la papelera de ${v.nombre}")
                Estado.escribirSeguro(File(d, "info.json"), Json.escribir(obj("p" to v.relativa(f), "d" to f.isDirectory, "t" to if (f.isFile) f.length() else 0, "fecha" to System.currentTimeMillis())).toByteArray())
                if (!f.renameTo(File(d, f.name))) { d.deleteRecursively(); throw Falla(500, "No se pudo borrar ${f.name}. Puede que esté en uso") }
                ids.add(id)
            }
        }
        ps.map { v.relativa(v.ruta(it).parentFile) }.toSet().forEach { n.indice.tocar(vol, it) }
        return ids
    }

    fun papelera(): Lista {
        val out = lista()
        for (v in n.discos.todos()) File(v.oculta, "papelera").listFiles()?.forEach { d ->
            try { val i = Json.leerObj(File(d, "info.json").readText()); val p = i.txt("p")
                out.add(obj("v" to v.id, "id" to d.name, "n" to p.substringAfterLast('/'), "p" to p, "d" to i.si("d"), "t" to i.num("t"), "fecha" to i.num("fecha"), "disco" to v.nombre, "c" to if (i.si("d")) "carpeta" else Clase.de(p)))
            } catch (_: Exception) {}
        }
        out.sortByDescending { (it as Obj).num("fecha") }
        return out
    }

    private fun enPapelera(v: Volumen, id: String): File {
        if (!Regex("\\d+-[0-9a-f]{6}").matches(id)) throw Falla(400, "No está en la papelera")
        return File(v.oculta, "papelera/$id").also { if (!it.isDirectory) throw Falla(404, "Ya no está en la papelera") }
    }

    fun restaurar(vol: String, id: String): String {
        val v = n.discos.pedir(vol); escribible(v); val d = enPapelera(v, id)
        val destino = v.ruta(Json.leerObj(File(d, "info.json").readText()).txt("p")); destino.parentFile.mkdirs()
        val g = libre(destino.parentFile, destino.name)
        if (!File(d, destino.name).renameTo(g)) throw Falla(500, "No se pudo restaurar")
        d.deleteRecursively(); n.indice.tocar(vol, v.relativa(g.parentFile)); return v.relativa(g)
    }

    fun vaciar(vol: String?, id: String?) {
        if (vol != null && id != null) { val v = n.discos.pedir(vol); escribible(v); enPapelera(v, id).deleteRecursively(); return }
        n.exigirEscritura()
        n.tareas.lanzar("Vaciar la papelera") { t ->
            for (v in n.discos.todos()) if (!v.soloLectura) File(v.oculta, "papelera").listFiles()?.forEach { t.seguir(); it.deleteRecursively() }; null
        }
    }

    fun purgar(dias: Long) {
        if (dias <= 0) return
        val lim = System.currentTimeMillis() - dias * 86_400_000L
        for (v in n.discos.todos()) if (!v.soloLectura) {
            File(v.oculta, "papelera").listFiles()?.forEach { if ((it.name.substringBefore('-').toLongOrNull() ?: Long.MAX_VALUE) < lim) it.deleteRecursively() }
            File(v.oculta, "subidas").listFiles()?.forEach { if (it.lastModified() < System.currentTimeMillis() - 7 * 86_400_000L) it.delete() }
        }
    }

    // ---- Subidas por partes: si se corta el Wi-Fi, continúan donde iban ----

    private val candados = ConcurrentHashMap<String, Any>()
    private fun parte(v: Volumen, id: String): File {
        if (!Regex("[A-Za-z0-9_-]{8,64}").matches(id)) throw Falla(400, "Subida inválida")
        return File(v.oculta, "subidas/$id.parte")
    }
    fun vaPor(vol: String, id: String): Long = parte(n.discos.pedir(vol), id).let { if (it.exists()) it.length() else 0 }

    fun subir(vol: String, p: String, nombre: String, id: String, off: Long, total: Long, fecha: Long, modo: String, e: InputStream): Obj {
        val v = n.discos.pedir(vol); escribible(v); val d = v.ruta(p); val nom = nombreBueno(nombre); val t = parte(v, id)
        synchronized(candados.computeIfAbsent("$vol/$id") { Any() }) {
            t.parentFile.mkdirs()
            val tengo = if (t.exists()) t.length() else 0
            if (off != tengo) return obj("tengo" to tengo, "listo" to false)
            if (total - tengo > v.raiz.usableSpace) throw Falla(507, "No cabe en ${v.nombre}")
            FileOutputStream(t, true).use { o ->
                val b = ByteArray(256 * 1024); var van = tengo
                while (true) { val k = e.read(b); if (k < 0) break; van += k; if (van > total) throw Falla(400, "Llegó más de lo esperado"); o.write(b, 0, k) }
                if (van == total) try { o.fd.sync() } catch (_: IOException) {}
            }
            if (t.length() < total) return obj("tengo" to t.length(), "listo" to false)
            if (!d.isDirectory && !d.mkdirs()) throw Falla(500, "No se pudo crear la carpeta")
            var g = File(d, nom)
            if (g.exists()) when (modo) {
                "saltar" -> { t.delete(); return obj("listo" to true, "saltado" to true, "p" to v.relativa(g)) }
                "reemplazar" -> { if (g.isDirectory) throw Falla(409, "Ya hay una carpeta con ese nombre"); borrar(vol, listOf(v.relativa(g)), false) }
                else -> g = libre(d, nom)
            }
            if (!t.renameTo(g)) throw Falla(500, "No se pudo guardar $nom")
            if (fecha > 0) g.setLastModified(fecha)
            candados.remove("$vol/$id")
            n.indice.tocar(vol, v.relativa(d))
            return obj("listo" to true, "p" to v.relativa(g), "n" to g.name)
        }
    }

    // ---- Mover y copiar ----

    private fun peso(f: File, t: Tarea): Long {
        if (f.isFile) return f.length()
        var s = 0L
        Files.walkFileTree(f.toPath(), object : SimpleFileVisitor<Path>() {
            override fun visitFile(p: Path, a: BasicFileAttributes): FileVisitResult { t.seguir(); s += a.size(); return FileVisitResult.CONTINUE }
            override fun visitFileFailed(p: Path, e: IOException) = FileVisitResult.CONTINUE
        })
        return s
    }

    fun copiarArchivo(a: File, b: File, t: Tarea?) {
        val tmp = File(b.parentFile, ".${Cripto.ficha(6)}.nimbotmp")
        try {
            FileInputStream(a).use { i -> FileOutputStream(tmp).use { o ->
                val buf = ByteArray(256 * 1024)
                while (true) { t?.seguir(); val k = i.read(buf); if (k < 0) break; o.write(buf, 0, k); t?.let { it.hecho += k } }
            } }
            if (tmp.length() != a.length()) throw IOException("La copia de ${a.name} quedó incompleta")
            tmp.setLastModified(a.lastModified())
            if (!tmp.renameTo(b)) throw IOException("No se pudo guardar ${b.name}")
        } finally { tmp.delete() }
    }

    private fun copiarArbol(a: File, b: File, t: Tarea) {
        t.seguir()
        if (a.isDirectory) { b.mkdirs(); a.listFiles()?.forEach { if (!it.name.equals(OCULTA, true)) copiarArbol(it, File(b, it.name), t) }; b.setLastModified(a.lastModified()) }
        else { t.detalle = a.name; copiarArchivo(a, b, t) }
    }

    fun trasladar(v1: String, ps: List<String>, v2: String, p2: String, mover: Boolean): Tarea? {
        val a = n.discos.pedir(v1); val b = n.discos.pedir(v2); escribible(b); if (mover) escribible(a)
        val d = b.ruta(p2); if (!d.isDirectory) throw Falla(404, "La carpeta de destino ya no existe")
        val fs = ps.map { a.ruta(it) }
        for (f in fs) {
            if (f == a.raiz) throw Falla(400, "No se puede mover el disco entero")
            if (!f.exists()) throw Falla(404, "${f.name} ya no existe")
            if (v1 == v2 && (d.path + "/").startsWith(f.path + "/")) throw Falla(400, "No se puede meter ${f.name} dentro de sí misma")
        }
        val tocar = { fs.map { a.relativa(it.parentFile) }.toSet().forEach { n.indice.tocar(v1, it) }; n.indice.tocar(v2, b.relativa(d)) }
        if (mover && v1 == v2) {
            for (f in fs) if (f.parentFile != d) { val g = libre(d, f.name); if (!f.renameTo(g)) throw Falla(500, "No se pudo mover ${f.name}"); moverMarcas(v1, a.relativa(f), v2, b.relativa(g)) }
            tocar(); return null
        }
        val que = if (fs.size == 1) fs[0].name else "${fs.size} elementos"
        return n.tareas.lanzar("${if (mover) "Mover" else "Copiar"} $que a ${b.nombre}", v1, v2) { t ->
            t.total = fs.sumOf { peso(it, t) }
            if (t.total > b.raiz.usableSpace) throw Falla(507, "No cabe en ${b.nombre}")
            for (f in fs) {
                val g = libre(d, f.name)
                try { copiarArbol(f, g, t) } catch (e: Throwable) { g.deleteRecursively(); throw e }
                // El original se borra solo cuando su copia ya está completa.
                if (mover) { if (!f.deleteRecursively()) throw Falla(500, "Se copió ${f.name}, pero no se pudo quitar el original"); moverMarcas(v1, a.relativa(f), v2, b.relativa(g)) }
            }
            tocar(); null
        }
    }

    // ---- ZIP ----

    fun zipAl(vol: String, ps: List<String>, o: OutputStream, t: Tarea? = null) {
        val v = n.discos.pedir(vol)
        ZipOutputStream(BufferedOutputStream(o, 64 * 1024)).use { z ->
            z.setLevel(if (t == null) 1 else 6)
            val b = ByteArray(128 * 1024)
            fun mete(f: File, r: String) {
                t?.seguir(); if (f.name.equals(OCULTA, true)) return
                if (f.isDirectory) { z.putNextEntry(ZipEntry("$r/")); z.closeEntry(); f.listFiles()?.sortedBy { it.name }?.forEach { mete(it, "$r/${it.name}") }; return }
                t?.detalle = f.name
                z.putNextEntry(ZipEntry(r).apply { time = f.lastModified() })
                FileInputStream(f).use { i -> while (true) { t?.seguir(); val k = i.read(b); if (k < 0) break; z.write(b, 0, k); t?.let { it.hecho += k } } }
                z.closeEntry()
            }
            for (p in ps) v.ruta(p).let { if (it.exists()) mete(it, it.name.ifEmpty { v.nombre }) }
        }
    }

    fun comprimir(vol: String, ps: List<String>, nombre: String): Tarea {
        val v = n.discos.pedir(vol); escribible(v); val fs = ps.map { v.ruta(it) }; if (fs.isEmpty() || fs.any { it == v.raiz }) throw Falla(400, "Elige qué comprimir")
        val d = fs[0].parentFile; val nom = nombreBueno(nombre).let { if (it.endsWith(".zip", true)) it else "$it.zip" }
        return n.tareas.lanzar("Comprimir $nom", vol) { t ->
            t.total = fs.sumOf { peso(it, t) }
            val tmp = File(d, ".${Cripto.ficha(6)}.nimbotmp")
            try { FileOutputStream(tmp).use { zipAl(vol, ps, it, t) }; val g = libre(d, nom); if (!tmp.renameTo(g)) throw IOException("No se pudo guardar"); n.indice.tocar(vol, v.relativa(d)); null }
            finally { tmp.delete() }
        }
    }

    fun extraer(vol: String, p: String): Tarea {
        val v = n.discos.pedir(vol); escribible(v); val f = v.ruta(p); if (!f.isFile) throw Falla(404, "Ese archivo ya no existe")
        if (Clase.ext(f.name) !in setOf("zip", "apk", "jar", "xapk", "apks")) throw Falla(400, "Por ahora solo se pueden extraer archivos ZIP")
        return n.tareas.lanzar("Extraer ${f.name}", vol) { t ->
            val d = libre(f.parentFile, f.nameWithoutExtension); d.mkdirs(); val base = d.canonicalPath + File.separator
            try {
                val z = try { ZipFile(f) } catch (e: ZipException) { throw Falla(400, "Ese ZIP está dañado o incompleto") }
                z.use {
                    val es = it.entries().toList(); t.total = es.sumOf { e -> maxOf(0, e.size) }
                    if (t.total > v.raiz.usableSpace) throw Falla(507, "No cabe en ${v.nombre}")
                    val b = ByteArray(128 * 1024); var margen = v.raiz.usableSpace - 50_000_000
                    for (e in es) {
                        t.seguir()
                        val limpio = e.name.replace('\\', '/').split('/').filter { s -> s.isNotEmpty() && s != "." }
                        if (limpio.isEmpty() || limpio.any { s -> s == ".." || s.equals(OCULTA, true) }) continue
                        val g = File(d, limpio.joinToString("/") { s -> s.replace(Regex("[:*?\"<>|]"), "_") })
                        if (!g.canonicalPath.startsWith(base)) continue
                        if (e.isDirectory) { g.mkdirs(); continue }
                        g.parentFile.mkdirs(); t.detalle = g.name
                        it.getInputStream(e).use { i -> FileOutputStream(g).use { o -> while (true) { t.seguir(); val k = i.read(b); if (k < 0) break; margen -= k; if (margen < 0) throw Falla(507, "Ya no hay espacio en ${v.nombre}"); o.write(b, 0, k); t.hecho += k } } }
                        if (e.time > 0) g.setLastModified(e.time)
                    }
                }
            } catch (e: Throwable) { d.deleteRecursively(); throw e }
            n.indice.tocar(vol, v.relativa(f.parentFile)); null
        }
    }

    // ---- Texto ----

    fun leerTexto(vol: String, p: String): Obj {
        val f = n.discos.pedir(vol).ruta(p); if (!f.isFile) throw Falla(404, "Ese archivo ya no existe")
        if (f.length() > 3_000_000) throw Falla(413, "Es muy grande para editarlo aquí (máximo 3 MB)")
        val b = f.readBytes(); if (b.take(4000).any { it.toInt() == 0 }) throw Falla(400, "No es un archivo de texto")
        val u = try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { null }
        return obj("texto" to (u ?: String(b, Charsets.ISO_8859_1)), "m" to f.lastModified(), "latin" to (u == null))
    }

    fun guardarTexto(vol: String, p: String, texto: String, visto: Long, latin: Boolean): Obj {
        val v = n.discos.pedir(vol); escribible(v); val f = v.ruta(p); nombreBueno(f.name)
        if (f.isDirectory) throw Falla(400, "Eso es una carpeta")
        if (visto > 0 && f.exists() && f.lastModified() != visto) throw Falla(409, "Ese archivo cambió desde que lo abriste", "cambio")
        val datos = texto.toByteArray(if (latin) Charsets.ISO_8859_1 else Charsets.UTF_8)
        if (f.isFile && f.length() < 3_000_000) guardarVersion(v, f, datos)
        val tmp = File(f.parentFile, ".${Cripto.ficha(6)}.nimbotmp")
        try { tmp.writeBytes(datos); if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw IOException("No se pudo guardar") } } finally { tmp.delete() }
        n.indice.tocar(vol, v.relativa(f.parentFile)); return obj("m" to f.lastModified())
    }

    // ---- Versiones anteriores de lo que se edita ----

    private fun cajon(v: Volumen, f: File) = File(v.oculta, "versiones/" + Cripto.sha(v.relativa(f)).take(20))
    private fun guardarVersion(v: Volumen, f: File, nuevo: ByteArray) {
        try {
            val b = f.readBytes(); if (b.isEmpty() || b.contentEquals(nuevo)) return
            val d = cajon(v, f); d.mkdirs(); val ya = d.listFiles()?.sortedBy { it.name } ?: emptyList()
            // Guardados muy seguidos cuentan como uno solo.
            if (ya.isNotEmpty() && System.currentTimeMillis() - (ya.last().name.toLongOrNull() ?: 0) < 60_000) return
            File(d, System.currentTimeMillis().toString()).writeBytes(b); if (ya.size >= 20) ya.take(ya.size - 19).forEach { it.delete() }
        } catch (e: IOException) { n.registro("Versión: $e") }
    }
    fun versiones(vol: String, p: String): Lista { val v = n.discos.pedir(vol); return lista(cajon(v, v.ruta(p)).listFiles()?.sortedByDescending { it.name }?.map { obj("f" to (it.name.toLongOrNull() ?: 0), "t" to it.length()) } ?: emptyList()) }
    fun version(vol: String, p: String, f: Long): String {
        val v = n.discos.pedir(vol); val g = File(cajon(v, v.ruta(p)), f.toString()); if (!g.isFile) throw Falla(404, "Esa versión ya no está"); val b = g.readBytes()
        return try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { String(b, Charsets.ISO_8859_1) }
    }

    fun huella(vol: String, p: String): Tarea {
        val f = n.discos.pedir(vol).ruta(p); if (!f.isFile) throw Falla(404, "Ese archivo ya no existe")
        return n.tareas.lanzar("Huella de ${f.name}", vol) { t ->
            t.total = f.length(); val a = java.security.MessageDigest.getInstance("SHA-256"); val m = java.security.MessageDigest.getInstance("MD5"); val b = ByteArray(256 * 1024)
            FileInputStream(f).use { while (true) { t.seguir(); val k = it.read(b); if (k < 0) break; a.update(b, 0, k); m.update(b, 0, k); t.hecho += k } }
            obj("sha" to Cripto.hex(a.digest()), "md5" to Cripto.hex(m.digest()))
        }
    }

    // ---- Limpieza ----

    private val basura = Regex("(?i)(thumbs\\.db|desktop\\.ini|\\.ds_store|\\._.*|.*\\.nimbotmp|~\\$.*)")
    private fun propios() = n.discos.todos().filter { !it.soloLectura && it.tipo != "equipo" }
    /** Carpetas sin nada adentro (ni en sus subcarpetas) y archivos que el sistema deja regados. */
    private fun sobras(v: Volumen): Pair<List<File>, List<File>> {
        val vacias = ArrayList<File>(); val feos = ArrayList<File>()
        fun ve(d: File): Boolean {
            var hay = false; val mias = ArrayList<File>()
            for (x in d.listFiles() ?: return true) {
                if (x.name.equals(OCULTA, true) || x.name == ".boveda" || x.name == "lost+found" || x.name == "LOST.DIR" || x.name == "Android" || x.name == "System Volume Information") { hay = true; continue }
                if (Files.isSymbolicLink(x.toPath())) { hay = true; continue }
                if (x.isDirectory) { if (ve(x)) hay = true else mias.add(x) } else if (basura.matches(x.name)) feos.add(x) else hay = true
            }
            if (hay || d == v.raiz) vacias.addAll(mias)
            return hay
        }
        ve(v.raiz); return vacias to feos
    }
    private fun pesoDe(d: File) = d.walk().filter { it.isFile }.sumOf { it.length() }
    fun limpieza(): Obj {
        val c = lista(); val f = lista()
        for (v in propios()) { val (a, b) = sobras(v); a.take(300).forEach { c.add(obj("v" to v.id, "p" to v.relativa(it), "disco" to v.nombre)) }; b.take(300).forEach { f.add(obj("v" to v.id, "p" to v.relativa(it), "disco" to v.nombre, "t" to it.length())) } }
        return obj("carpetas" to c, "basura" to f, "minis" to pesoDe(File(n.plataforma.cache, "mini")), "papelera" to propios().sumOf { pesoDe(File(it.oculta, "papelera")) },
            "retirados" to propios().sumOf { pesoDe(File(it.oculta, "retirados")) }, "medias" to propios().sumOf { pesoDe(File(it.oculta, "subidas")) })
    }
    fun limpiar(que: Set<String>): Int {
        n.exigirEscritura(); var k = 0
        for (v in propios()) {
            if ("carpetas" in que || "basura" in que) { val (a, b) = sobras(v); if ("basura" in que) b.forEach { if (it.delete()) k++ }
                if ("carpetas" in que) (if ("basura" in que) sobras(v).first else a).forEach { d -> if (d.walk().none { it.isFile } && d.deleteRecursively()) k++ }; n.indice.tocar(v.id, "/") }
            if ("retirados" in que) File(v.oculta, "retirados").deleteRecursively()
            if ("medias" in que) File(v.oculta, "subidas").deleteRecursively()
        }
        if ("minis" in que) File(n.plataforma.cache, "mini").deleteRecursively()
        return k
    }

    // ---- Traer un archivo de internet directo a la nube ----

    fun traer(enlace: String, vol: String, p: String): Tarea {
        val v = n.discos.pedir(vol); escribible(v); val d = v.ruta(p)
        val u = try { java.net.URL(enlace.trim()) } catch (e: Exception) { throw Falla(400, "Ese enlace no se entiende") }
        if (u.protocol !in setOf("http", "https")) throw Falla(400, "Solo enlaces http o https")
        return n.tareas.lanzar("Descargar de ${u.host}", vol) { t ->
            val c = u.openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 15_000; c.readTimeout = 30_000; c.setRequestProperty("User-Agent", "Mozilla/5.0 Nimbo")
            try {
                if (c.responseCode !in 200..299) throw Falla(400, "La página contestó ${c.responseCode}")
                val disp = c.getHeaderField("Content-Disposition") ?: ""
                val nom = Regex("filename\\*=UTF-8''([^;]+)").find(disp)?.let { ServidorHttp.dec(it.groupValues[1], false) }
                    ?: Regex("filename=\"?([^\";]+)").find(disp)?.groupValues?.get(1) ?: ServidorHttp.dec(c.url.path.substringAfterLast('/'), false).ifEmpty { u.host + ".html" }
                t.total = c.contentLengthLong.coerceAtLeast(0); t.detalle = nom
                if (t.total > v.raiz.usableSpace) throw Falla(507, "No cabe en ${v.nombre}")
                val tmp = File(d, ".${Cripto.ficha(6)}.nimbotmp")
                try {
                    c.inputStream.use { i -> FileOutputStream(tmp).use { o -> val b = ByteArray(128 * 1024); while (true) { t.seguir(); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); t.hecho += k } } }
                    if (t.total > 0 && t.hecho < t.total) throw Falla(500, "Se cortó la descarga")
                    val g = libre(d, nombreBueno(nom)); if (!tmp.renameTo(g)) throw IOException("No se pudo guardar"); n.indice.tocar(vol, v.relativa(d)); null
                } finally { tmp.delete() }
            } catch (e: java.net.UnknownHostException) { throw Falla(400, "No se encontró ${u.host}. Revisa el internet") }
            finally { c.disconnect() }
        }
    }

    // ---- Ordenar una carpeta revuelta ----

    fun ordenar(vol: String, p: String, por: String, prueba: Boolean): Obj {
        val v = n.discos.pedir(vol); if (!prueba) escribible(v); val d = v.ruta(p)
        val nombres = mapOf("foto" to "Fotos", "video" to "Videos", "musica" to "Música", "doc" to "Documentos", "codigo" to "Código", "zip" to "Comprimidos", "app" to "Aplicaciones", "otro" to "Otros")
        val meses = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
        val plan = LinkedHashMap<String, MutableList<File>>()
        d.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.sortedBy { it.name }?.forEach { f ->
            val a = if (por == "fecha") { val c = java.util.Calendar.getInstance().apply { timeInMillis = Indice.fecha(f.name, f.lastModified()) }; "${c.get(java.util.Calendar.YEAR)}/${"%02d".format(c.get(java.util.Calendar.MONTH) + 1)} ${meses[c.get(java.util.Calendar.MONTH)]}" }
                else nombres[Clase.de(f.name)]!!
            plan.getOrPut(a) { ArrayList() }.add(f)
        }
        val hechos = lista()
        if (!prueba) for ((a, fs) in plan) { val g = File(d, a); g.mkdirs(); for (f in fs) { val h = libre(g, f.name); if (f.renameTo(h)) { hechos.add(obj("de" to v.relativa(f), "a" to v.relativa(h))); moverMarcas(vol, v.relativa(f), vol, v.relativa(h)) } } }
        if (!prueba) n.indice.tocar(vol, v.relativa(d))
        return obj("plan" to plan.map { (a, fs) -> obj("carpeta" to a, "cuantos" to fs.size) }, "hechos" to hechos)
    }

    fun deshacerOrden(vol: String, hechos: List<Obj>): Int {
        val v = n.discos.pedir(vol); escribible(v); var k = 0; val vacias = LinkedHashSet<File>()
        for (h in hechos) { val a = v.ruta(h.txt("a")); val b = v.ruta(h.txt("de")); if (a.isFile && !b.exists() && a.renameTo(b)) { k++; vacias.add(a.parentFile); moverMarcas(vol, h.txt("a"), vol, h.txt("de")) } }
        vacias.forEach { it.delete(); if (it.parentFile != v.raiz) it.parentFile?.delete() }
        hechos.map { it.txt("de").substringBeforeLast('/').ifEmpty { "/" } }.toSet().forEach { n.indice.tocar(vol, it) }
        return k
    }

    /**
     * Deja [b] igual que [a]. Lo que cambió o se borró en [a] no se pierde: pasa a [retirados].
     * Se usa para las copias automáticas y para llevar "Mi nube" dentro de un disco.
     */
    fun espejo(a: File, b: File, retirados: File?, t: Tarea?): Int {
        var k = 0
        if (!a.isDirectory) throw Falla(404, "La carpeta de origen no está")
        if (!b.isDirectory && !b.mkdirs()) throw IOException("No se pudo crear ${b.name}")
        val hay = a.listFiles() ?: throw Falla(500, "No se pudo leer ${a.name}")
        val quedan = hay.map { it.name }.toHashSet()
        fun quitar(f: File) {
            if (retirados == null) { f.deleteRecursively(); return }
            retirados.mkdirs(); if (!f.renameTo(libre(retirados, f.name))) f.deleteRecursively()
        }
        b.listFiles()?.forEach { if (it.name !in quedan && !it.name.equals(OCULTA, true)) { quitar(it); k++ } }
        for (f in hay) {
            t?.seguir(); if (f.name.equals(OCULTA, true) || f.name.endsWith(".nimbotmp")) continue
            val g = File(b, f.name)
            if (f.isDirectory) { if (g.isFile) quitar(g); k += espejo(f, g, retirados?.let { File(it, f.name) }, t); continue }
            // 2 segundos de margen: es la precisión de fecha de FAT32.
            if (g.isFile && g.length() == f.length() && Math.abs(g.lastModified() - f.lastModified()) <= 2000) continue
            t?.detalle = f.name
            if (g.exists()) quitar(g)
            copiarArchivo(f, g, t); k++
        }
        return k
    }
}
