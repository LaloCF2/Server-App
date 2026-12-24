package com.lalocf.nimbo.core

import java.io.*
import java.nio.file.*
import java.nio.file.attribute.BasicFileAttributes
import java.text.Normalizer
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Lista en memoria de lo que hay en cada disco. Con ella buscar, ver fotos y medir espacio es inmediato. */
class Indice(private val n: Nucleo) {
    class Item(@JvmField val dir: String, @JvmField val nom: String, @JvmField val tam: Long, @JvmField val fecha: Long, @JvmField val clase: String, @JvmField val esDir: Boolean) {
        val ruta get() = if (dir == "/") "/$nom" else "$dir/$nom"
        /** Para fotos: la fecha que trae el nombre vale más que la del archivo, que se pierde al copiar. */
        val tomada get() = if (clase == "foto" || clase == "video") fecha(nom, fecha) else fecha
    }
    private val vols = ConcurrentHashMap<String, List<Item>>()
    private val listos = ConcurrentHashMap.newKeySet<String>()
    private val hilo = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "nimbo-indice").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val pendientes = HashMap<String, MutableSet<String>>()
    @Volatile var version = 0L; private set
    private val tope = if (n.plataforma.gamaBaja) 120_000 else 500_000

    fun listo(v: String) = v in listos
    fun olvidar(v: String) { soltar(v); archivo(v).delete() }
    fun soltar(v: String) { vols.remove(v); listos.remove(v); version++ }
    fun parar() { hilo.shutdownNow() }
    private fun archivo(v: String) = File(n.plataforma.cache, "indice-$v.bin")

    /** Pone al día la lista de discos: los nuevos se leen completos en segundo plano. */
    fun revisar(todo: Boolean = false) {
        val hay = n.discos.todos().toList()
        vols.keys.filter { k -> hay.none { it.id == k } }.forEach(::soltar)
        for (v in hay) if (todo || (!vols.containsKey(v.id))) {
            if (!vols.containsKey(v.id)) vols[v.id] = cargar(v.id) ?: emptyList()
            try { hilo.execute { completo(v) } } catch (_: java.util.concurrent.RejectedExecutionException) {}
        }
    }

    private fun completo(v: Volumen) {
        if (n.discos.buscar(v.id)?.raiz != v.raiz) return
        try {
            val l = recorrer(v, v.raiz)
            if (n.discos.buscar(v.id)?.raiz != v.raiz) return
            vols[v.id] = l; listos.add(v.id); version++; guardar(v.id, l)
        } catch (e: Exception) { n.registro("Índice de ${v.nombre}: $e") }
    }

    private fun recorrer(v: Volumen, desde: File): List<Item> {
        val out = ArrayList<Item>()
        val saltar = setOf(OCULTA, ".boveda", "LOST.DIR", "lost+found", "System Volume Information", "\$RECYCLE.BIN", ".thumbnails", ".Trash-1000", ".Trashes", ".Spotlight-V100", ".fseventsd")
        val r = v.raiz.path; val raiz = desde.toPath()
        // Un disco que está dentro de otro ("Mi nube" en el almacenamiento) se lee una sola vez: si no, sus archivos parecerían repetidos.
        val otros = n.discos.todos().filter { it.id != v.id }.map { it.raiz.toPath() }.toSet()
        val dirs = HashMap<Path, String>()
        fun rel(p: Path): String = dirs.getOrPut(p) { val s = p.toString().removePrefix(r).replace(File.separatorChar, '/').trim('/'); "/$s" }
        Files.walkFileTree(raiz, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(d: Path, a: BasicFileAttributes): FileVisitResult {
                if (d != raiz) {
                    val nom = d.fileName.toString()
                    if (nom in saltar || d in otros) return FileVisitResult.SKIP_SUBTREE
                    val m = rel(d.parent)
                    if (v.tipo == "equipo" && m == "/Android") return FileVisitResult.SKIP_SUBTREE
                    out.add(Item(m, nom, 0, a.lastModifiedTime().toMillis(), "carpeta", true))
                }
                return if (out.size > tope) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
            }
            override fun visitFile(f: Path, a: BasicFileAttributes): FileVisitResult {
                val nom = f.fileName.toString()
                if (!nom.endsWith(".nimbotmp")) out.add(Item(rel(f.parent), nom, a.size(), a.lastModifiedTime().toMillis(), Clase.de(nom), false))
                return if (out.size > tope) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(f: Path, e: IOException) = FileVisitResult.CONTINUE
        })
        out.trimToSize(); return out
    }

    /** Algo cambió en esa carpeta: se vuelve a leer solo ella, juntando cambios seguidos. */
    fun tocar(vol: String, dir: String) {
        synchronized(pendientes) { val s = pendientes.getOrPut(vol) { HashSet() }; val vacio = s.isEmpty(); s.add(dir); if (!vacio) return }
        try { hilo.schedule({ aplicar(vol) }, 700, TimeUnit.MILLISECONDS) } catch (_: java.util.concurrent.RejectedExecutionException) {}
    }
    private fun aplicar(vol: String) {
        val ds = synchronized(pendientes) { pendientes.remove(vol) ?: return }
        val v = n.discos.buscar(vol) ?: return
        val raices = ds.filter { d -> ds.none { it != d && (it == "/" || d.startsWith("$it/")) } }
        try {
            var l = vols[vol] ?: emptyList()
            for (d in raices) {
                val f = v.ruta(d)
                if (d != "/") { // si la carpeta es nueva, también hay que anotarla en su madre
                    val m = f.parentFile.let(v::relativa); val nom = f.name
                    l = l.filter { !(it.dir == m && it.nom == nom) && it.dir != d && !it.dir.startsWith("$d/") }
                    if (f.isDirectory) l = l + Item(m, nom, 0, f.lastModified(), "carpeta", true)
                    // y las de arriba, si tampoco estaban
                    var g = f.parentFile
                    while (g != null && g != v.raiz) { val mm = v.relativa(g.parentFile); val nn = g.name; if (l.none { it.esDir && it.dir == mm && it.nom == nn }) l = l + Item(mm, nn, 0, g.lastModified(), "carpeta", true); g = g.parentFile }
                } else l = emptyList()
                if (f.isDirectory) l = l + recorrer(v, f)
            }
            vols[vol] = l; version++; guardar(vol, l)
        } catch (e: Exception) { n.registro("Índice: $e") }
    }

    private fun guardar(v: String, l: List<Item>) = try {
        DataOutputStream(BufferedOutputStream(FileOutputStream(File(archivo(v).path + ".tmp")), 65536)).use { o ->
            o.writeInt(3); o.writeInt(l.size); var ult = ""
            for (i in l) { o.writeUTF(if (i.dir == ult) "" else i.dir); ult = i.dir; o.writeUTF(i.nom); o.writeLong(i.tam); o.writeLong(i.fecha); o.writeBoolean(i.esDir) }
        }
        File(archivo(v).path + ".tmp").renameTo(archivo(v)); Unit
    } catch (_: Exception) {}
    private fun cargar(v: String): List<Item>? = try {
        DataInputStream(BufferedInputStream(FileInputStream(archivo(v)), 65536)).use { e ->
            if (e.readInt() != 3) null else { var ult = ""; val k = e.readInt(); ArrayList<Item>(k).apply { repeat(k) { val d = e.readUTF(); if (d.isNotEmpty()) ult = d; val nom = e.readUTF(); val t = e.readLong(); val f = e.readLong(); val x = e.readBoolean(); add(Item(ult, nom, t, f, if (x) "carpeta" else Clase.de(nom), x)) } } }
        }
    } catch (_: Exception) { null }

    // ---- Consultas ----

    private inline fun cada(f: (String, Item) -> Unit) { for ((v, l) in vols) for (i in l) f(v, i) }
    private fun json(v: String, i: Item) = obj("v" to v, "p" to i.ruta, "n" to i.nom, "d" to i.esDir, "t" to i.tam, "m" to i.fecha, "c" to i.clase)

    fun buscar(q: String, clase: String, vol: String, max: Int, minimo: Long = 0, desde: Long = 0): Lista {
        val ps = plano(q).split(' ').filter { it.isNotEmpty() }; if (ps.isEmpty() && clase.isEmpty() && minimo == 0L && desde == 0L) return lista()
        class R(val v: String, val i: Item, val s: Int)
        val r = ArrayList<R>()
        cada { v, i ->
            if ((vol.isEmpty() || v == vol) && (clase.isEmpty() || i.clase == clase) && i.tam >= minimo && i.fecha >= desde) {
                val t = plano(i.nom)
                if (ps.all { it in t }) r.add(R(v, i, if (ps.isEmpty()) 0 else (if (t.startsWith(ps[0])) 2 else 0) + (if (t.substringBeforeLast('.') == ps.joinToString(" ")) 4 else 0) + if (i.esDir) 1 else 0))
            }
        }
        r.sortWith(compareByDescending<R> { it.s }.thenByDescending { it.i.fecha })
        return lista(r.take(max).map { json(it.v, it.i) })
    }

    fun galeria(clases: Set<String>, desde: Int, cuantos: Int, vol: String): Obj {
        val r = galeriaOrdenada(clases, vol)
        return obj("total" to r.size, "hay" to r.drop(desde).take(cuantos).map { (v, i) -> obj("v" to v, "p" to i.ruta, "n" to i.nom, "t" to i.tam, "m" to i.tomada, "c" to i.clase) })
    }
    /** Fotos y videos de este mismo día en años anteriores. */
    fun unDiaComoHoy(): Lista {
        val h = Calendar.getInstance(); val c = Calendar.getInstance()
        return lista(galeriaOrdenada(setOf("foto", "video"), "").filter { (_, i) -> c.timeInMillis = i.tomada; c[Calendar.MONTH] == h[Calendar.MONTH] && c[Calendar.DAY_OF_MONTH] == h[Calendar.DAY_OF_MONTH] && c[Calendar.YEAR] < h[Calendar.YEAR] }
            .take(60).map { (v, i) -> obj("v" to v, "p" to i.ruta, "n" to i.nom, "t" to i.tam, "m" to i.tomada, "c" to i.clase) })
    }
    @Volatile private var memo: Triple<String, Long, List<Pair<String, Item>>>? = null
    private fun galeriaOrdenada(clases: Set<String>, vol: String): List<Pair<String, Item>> {
        val k = clases.sorted().joinToString() + "|" + vol; val ver = version
        memo?.let { if (it.first == k && it.second == ver) return it.third }
        class G(val v: String, val i: Item, val f: Long)
        val r = ArrayList<G>()
        cada { v, i -> if (i.clase in clases && (vol.isEmpty() || v == vol) && !i.nom.startsWith(".") && !(i.clase == "foto" && i.tam < 12_000)) r.add(G(v, i, i.tomada)) }
        r.sortByDescending { it.f }
        return r.map { it.v to it.i }.also { memo = Triple(k, ver, it) }
    }

    private val clasesMemo = ConcurrentHashMap<String, Pair<Long, Map<String, Long>>>()
    fun porClase(v: String): Map<String, Long> {
        val ver = version; clasesMemo[v]?.let { if (it.first == ver) return it.second }
        val m = TreeMap<String, Long>(); vols[v]?.forEach { if (!it.esDir) m[it.clase] = (m[it.clase] ?: 0) + it.tam }
        clasesMemo[v] = ver to m; return m
    }

    fun grandes(vol: String, max: Int): Lista {
        val pq = PriorityQueue<Pair<String, Item>>(compareBy { it.second.tam })
        cada { v, i -> if (!i.esDir && (vol.isEmpty() || v == vol)) { pq.add(v to i); if (pq.size > max) pq.poll() } }
        return lista(pq.sortedByDescending { it.second.tam }.map { json(it.first, it.second) })
    }

    fun carpetas(vol: String, dir: String): Lista {
        val m = HashMap<String, Long>(); val pre = if (dir == "/") "/" else "$dir/"
        vols[vol]?.forEach { if (!it.esDir && (it.dir == dir || it.dir.startsWith(pre))) { val r = it.ruta.removePrefix(pre); val c = if ('/' in r) r.substringBefore('/') else ""; m[c] = (m[c] ?: 0) + it.tam } }
        return lista(m.entries.sortedByDescending { it.value }.map { obj("n" to it.key, "t" to it.value) })
    }

    /** Compara el contenido completo: dos archivos solo salen juntos si son idénticos byte por byte. */
    fun repetidos(t: Tarea): Lista {
        val g = HashMap<Long, MutableList<Pair<String, Item>>>()
        cada { v, i -> if (!i.esDir && i.tam > 50_000) g.getOrPut(i.tam) { ArrayList() }.add(v to i) }
        val cand = g.filter { it.value.size > 1 }; t.total = cand.entries.sumOf { it.key * it.value.size }
        val out = lista(); val b = ByteArray(256 * 1024)
        for ((tam, fs) in cand.entries.sortedByDescending { it.key }) {
            fun firma(p: Pair<String, Item>, tope: Long): String? = try {
                val d = java.security.MessageDigest.getInstance("SHA-256"); t.detalle = p.second.nom; var q = tope
                FileInputStream(n.discos.pedir(p.first).ruta(p.second.ruta)).use { while (q > 0) { t.seguir(); val k = it.read(b, 0, minOf(b.size.toLong(), q).toInt()); if (k < 0) break; d.update(b, 0, k); q -= k } }; Cripto.hex(d.digest())
            } catch (e: Cancelada) { throw e } catch (e: Exception) { null }
            for (parecidos in fs.groupBy { firma(it, 65_536) }.filter { it.key != null && it.value.size > 1 }.values)
                for (iguales in (if (tam <= 65_536) listOf(parecidos) else parecidos.groupBy { firma(it, Long.MAX_VALUE) }.filter { it.key != null }.values))
                    if (iguales.size > 1) out.add(obj("t" to tam, "hay" to iguales.map { json(it.first, it.second) }))
            t.hecho += tam * fs.size
        }
        out.sortByDescending { (it as Obj).num("t") * ((it["hay"] as List<*>).size - 1) }
        return lista(out.take(300))
    }

    companion object {
        private val marcas = Regex("\\p{Mn}+")
        fun plano(s: String): String { val m = s.lowercase(); return if (m.all { it.code < 128 }) m else Normalizer.normalize(m, Normalizer.Form.NFD).replace(marcas, "") }
        private val patron = Regex("(?:^|\\D)(20[0-3]\\d|19[89]\\d)[-_.]?(0[1-9]|1[0-2])[-_.]?(0[1-9]|[12]\\d|3[01])(?:[-_. T]?(?:at )?([01]\\d|2[0-3])[-_.:]?([0-5]\\d)[-_.:]?([0-5]\\d))?(?:\\D|\\d{3}\\D|$)")
        fun fecha(nom: String, si: Long): Long {
            val m = patron.find(nom) ?: return si; val g = m.groupValues
            return GregorianCalendar(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toIntOrNull() ?: 12, g[5].toIntOrNull() ?: 0, g[6].toIntOrNull() ?: 0).timeInMillis
        }
    }
}
