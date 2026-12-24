package com.lalocf.nimbo.core

import java.io.File

const val OCULTA = ".nimbo"

class Volumen(val id: String, val raiz: File, val nombre: String, val tipo: String, val soloLectura: Boolean, val huella: String) {
    private val base: String by lazy { raiz.canonicalPath }
    val oculta: File get() = File(raiz, OCULTA)

    /** Convierte una ruta de la interfaz en un archivo real, sin dejar salir del disco. */
    fun ruta(p: String): File {
        val partes = p.split('/').filter { it.isNotEmpty() && it != "." }
        if (partes.any { it == ".." || it.equals(OCULTA, true) || '\\' in it || '\u0000' in it }) throw Falla(403, "Esa ruta no se puede abrir")
        if (partes.isEmpty()) return raiz
        val f = File(raiz, partes.joinToString("/"))
        val c = f.canonicalPath
        if (!c.startsWith(if (base.endsWith(File.separator)) base else base + File.separator)) throw Falla(403, "Esa ruta sale del disco")
        return f
    }
    fun relativa(f: File): String = "/" + f.path.removePrefix(raiz.path).replace(File.separatorChar, '/').trim('/')
}

/**
 * Los discos de la nube. Cada uno lleva su propio nombre interno en `.nimbo/disco.json`, así que se reconoce
 * en cualquier dispositivo, puerto o adaptador, y los favoritos y recientes siguen sirviendo.
 */
class Discos(private val n: Nucleo) {
    @Volatile private var activos: Map<String, Volumen> = emptyMap()
    /** Conectados que aún no son parte de la nube, o que traen otra nube. */
    @Volatile var sueltos: List<Suelto> = emptyList(); private set
    private val expulsados = HashSet<String>()

    class Suelto(val f: DiscoFisico, val nube: Obj?)

    fun todos(): Collection<Volumen> = activos.values
    fun buscar(id: String): Volumen? = activos[id]
    fun pedir(id: String): Volumen = activos[id] ?: throw Falla(404, "Ese disco no está conectado", "disco")

    @Synchronized fun refrescar(): Boolean {
        val fis = try { n.plataforma.discos() } catch (e: Exception) { n.registro("Discos: $e"); emptyList() }
        expulsados.retainAll(fis.map { it.huella }.toSet())
        val a = LinkedHashMap<String, Volumen>(); val s = ArrayList<Suelto>()
        val mia = n.idNube
        if (n.modo == "principal") {
            n.plataforma.miNube.mkdirs()
            a["nube"] = Volumen("nube", n.plataforma.miNube, "Mi nube", "nube", false, "nube")
            n.plataforma.interno?.let { if (n.equipo.leer { e -> e.si("interno") }) {
                val id = "equipo-" + n.equipoId; a[id] = Volumen(id, it, n.nombreEquipo, "equipo", false, id)
            } }
        }
        for (f in fis) {
            if (f.huella in expulsados) continue
            val ficha = leerFicha(f)
            val id = ficha?.txt("id")?.ifEmpty { null } ?: idDe(f)
            val conocido = n.estado.leer { it.hijo("discos")[id] as? Map<*, *> }
            val esMio = n.modo == "principal" && conocido != null && (ficha == null && f.soloLectura || ficha?.txt("nube") == mia)
            if (esMio && id !in a) a[id] = Volumen(id, f.raiz, conocido!!["nombre"] as? String ?: f.nombre, f.tipo, f.soloLectura, f.huella)
            else s.add(Suelto(f, Llavero.leerCabecera(f.raiz)))
        }
        val antes = activos.mapValues { it.value.raiz }
        activos = a; val cambio = antes != a.mapValues { it.value.raiz } || sueltos.map { it.f.huella } != s.map { it.f.huella }
        sueltos = s
        return cambio
    }

    private fun idDe(f: DiscoFisico) = "d" + Cripto.sha(f.huella).take(12)
    private fun leerFicha(f: DiscoFisico): Obj? = try { File(f.raiz, "$OCULTA/disco.json").let { if (it.isFile) Json.leerObj(it.readText()) else null } } catch (_: Exception) { null }

    fun agregar(huella: String, nombre: String): Volumen {
        val f = sueltos.find { it.f.huella == huella }?.f ?: throw Falla(404, "Ese disco ya no está conectado")
        val vieja = leerFicha(f)
        val id = if (vieja?.txt("nube") == n.idNube) vieja!!.txt("id") else if (f.soloLectura) idDe(f) else "d" + Cripto.hex(Cripto.bytes(6))
        val nom = nombre.trim().ifEmpty { f.nombre }.take(40)
        if (!f.soloLectura) {
            val o = File(f.raiz, OCULTA); if (!o.isDirectory && !o.mkdirs()) throw Falla(403, "El sistema no deja escribir en ese disco")
            File(o, ".nomedia").createNewFile()
            Estado.escribirSeguro(File(o, "disco.json"), Json.escribir(obj("id" to id, "nube" to n.idNube, "nombre" to nom)).toByteArray())
        }
        n.estado.cambiar { it.hijo("discos")[id] = obj("nombre" to nom, "tipo" to f.tipo, "alta" to System.currentTimeMillis(), "llevaNube" to false) }
        refrescar(); n.llavero.guardarEnDiscos(); n.indice.revisar()
        return pedir(id)
    }

    fun olvidar(id: String) {
        val v = buscar(id)
        if (v != null && !v.soloLectura) { File(v.oculta, "disco.json").delete(); File(v.oculta, "nube.dat").delete() }
        n.estado.cambiar { e ->
            e.hijo("discos").remove(id)
            e.hijos("favoritos").removeAll { it.txt("v") == id }; e.hijos("recientes").removeAll { it.txt("v") == id }
        }
        n.indice.olvidar(id); refrescar()
    }

    /** Deja de usar el disco para poder quitarlo sin dañar nada. Vuelve a entrar cuando se reconecta. */
    fun soltar(id: String) {
        val v = pedir(id)
        if (n.tareas.usa(id)) throw Falla(409, "Hay una tarea usando ese disco. Espera a que termine o cancélala")
        n.guardarYa()
        synchronized(this) { expulsados.add(v.huella) }
        n.indice.soltar(id); refrescar()
    }

    fun json(): Obj {
        val ds = n.estado.leer { it.hijo("discos").mapValues { (_, x) -> LinkedHashMap(x as Map<String, Any?>) } }
        val out = lista()
        for (v in activos.values) {
            val c = ds[v.id]
            out.add(obj("id" to v.id, "nombre" to v.nombre, "tipo" to v.tipo, "total" to v.raiz.totalSpace, "libre" to v.raiz.usableSpace,
                "lectura" to v.soloLectura, "conectado" to true, "clases" to n.indice.porClase(v.id), "listo" to n.indice.listo(v.id),
                "llevaNube" to (c?.get("llevaNube") == true), "copiaNube" to n.llavero.ultimaCopia[v.id]))
        }
        for ((id, c) in ds) if (id !in activos) out.add(obj("id" to id, "nombre" to c["nombre"], "tipo" to c["tipo"], "conectado" to false))
        val nue = sueltos.map { s ->
            obj("huella" to s.f.huella, "nombre" to s.f.nombre, "tipo" to s.f.tipo, "total" to s.f.raiz.totalSpace, "libre" to s.f.raiz.usableSpace, "lectura" to s.f.soloLectura,
                "nube" to s.nube?.let { obj("nombre" to it["nombre"], "equipo" to it["equipo"], "fecha" to it["fecha"], "mia" to (it.txt("id") == n.idNube), "epoca" to it["epoca"]) })
        }
        return obj("discos" to out, "nuevos" to nue)
    }
}

/** Guarda la nube cifrada en cada disco y la recupera en otro dispositivo con la contraseña. */
class Llavero(private val n: Nucleo) {
    val ultimaCopia = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val escrito = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun empaquetar(): ByteArray = n.estado.leer { e ->
        val s = e.hijo("sobre")
        Json.escribir(obj("v" to 1, "id" to e["id"], "nombre" to e["nombre"], "epoca" to e["epoca"], "rev" to e["rev"], "equipo" to n.nombreEquipo,
            "fecha" to System.currentTimeMillis(), "sal" to s["sal"], "vueltas" to s["vueltas"],
            "datos" to Cripto.b64(Cripto.cifrar(Cripto.de64(s.txt("llave")), Json.escribir(e).toByteArray())))).toByteArray()
    }

    fun guardarEnDiscos() {
        if (n.modo != "principal") return
        val rev = n.estado.rev; var paq: ByteArray? = null
        for (v in n.discos.todos()) if (v.tipo != "nube" && v.tipo != "equipo" && !v.soloLectura && escrito[v.id + v.raiz.path] != rev) try {
            val otra = leerCabecera(v.raiz)
            // Si el disco trae una versión más nueva de esta misma nube, no se pisa: este dispositivo se quedó atrás.
            if (otra != null && otra.txt("id") == n.idNube && otra.num("epoca") > n.epoca) { n.atrasado = otra; continue }
            Estado.escribirSeguro(File(v.oculta, "nube.dat"), paq ?: empaquetar().also { paq = it }, true)
            escrito[v.id + v.raiz.path] = rev; ultimaCopia[v.id] = System.currentTimeMillis()
        } catch (e: Exception) { n.registro("No se guardó la nube en ${v.nombre}: $e") }
    }

    fun olvidarEscritos() = escrito.clear()

    companion object {
        fun leerCabecera(raiz: File): Obj? {
            for (x in listOf("nube.dat", "nube.dat.antes")) try {
                val f = File(raiz, "$OCULTA/$x")
                if (f.isFile && f.length() < 20_000_000) return Json.leerObj(f.readText())
            } catch (_: Exception) {}
            return null
        }
        fun abrir(paquete: Obj, clave: String): Obj {
            val v = paquete.num("vueltas").toInt()
            if (v !in 1..5_000_000) throw Falla(400, "Ese archivo está dañado")
            val ll = Cripto.derivar(clave, Cripto.de64(paquete.txt("sal")), v)
            val t = try { Cripto.descifrar(ll, Cripto.de64(paquete.txt("datos"))) } catch (e: Exception) { throw Falla(401, "La contraseña no coincide") }
            return Json.leerObj(String(t))
        }
    }
}
