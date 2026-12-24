package com.lalocf.nimbo.core

import java.io.*

/**
 * El dispositivo de relevo: copia la llave de la nube y "Mi nube", y puede volverse el principal.
 * `epoca` cuenta las mudanzas: si dos dispositivos creen ser el principal, gana el de la época mayor.
 */
class Relevo(private val n: Nucleo) {
    @Volatile var estado = "buscando"; private set
    @Volatile var detalle = ""; private set
    @Volatile var alDia = 0L; private set
    @Volatile var principal: Obj? = null; private set
    @Volatile var avance = 0.0; private set
    @Volatile var mudando = false; private set
    private var hilo: Thread? = null
    private val turno = Any()

    fun json() = obj("estado" to estado, "detalle" to detalle, "alDia" to alDia, "principal" to principal, "avance" to avance, "mudando" to mudando,
        "nombre" to n.estado.leer { it["nombre"] }, "discos" to n.estado.leer { e -> e.hijo("discos").values.toList() })

    fun abrir() {
        alDia = n.equipo.leer { it.num("alDia") }
        hilo = Thread({
            while (!Thread.currentThread().isInterrupted && n.modo == "relevo") {
                val pasa = try { synchronized(turno) { vuelta() } } catch (e: InterruptedException) { break } catch (e: Exception) { anotar(e); false }
                if (pasa) { Thread({ try { tomarMando(false) } catch (e: Exception) { anotar(e) } }, "nimbo-mudanza").start(); break }
                try { Thread.sleep(if (estado == "aldia") 20_000 else 12_000) } catch (_: InterruptedException) { break }
            }
        }, "nimbo-relevo").apply { isDaemon = true; start() }
    }
    fun cerrar() { hilo?.interrupt(); hilo = null }

    private fun anotar(e: Exception) {
        if (e is Falla && e.codigo == 401) { estado = "clave"; detalle = "La contraseña de tu nube cambió. Escríbela otra vez" }
        else if (e is Falla) { estado = "error"; detalle = e.message ?: "" }
        else { estado = "buscando"; detalle = "No encuentro el dispositivo principal" }
        n.registro("Relevo: $e")
    }

    /** Busca al principal por su huella: primero donde estaba, luego en toda la red. */
    fun encontrar(): Remoto? {
        val v = n.equipo.leer { LinkedHashMap(it.hijo("vinculo")) }
        val r = n.localizar(v.txt("id"), v.txt("huella"), v.txt("ficha"), (v["urls"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()) ?: return null
        principal = r.second
        n.equipo.cambiar(false) { it.hijo("vinculo")["urls"] = lista(listOf(r.first.url) + ((v["urls"] as? List<*>) ?: emptyList<Any>()).filter { u -> u != r.first.url }.take(5)) }
        return r.first
    }

    private fun quien() = "equipo=${n.equipoId}&nombre=${java.net.URLEncoder.encode(n.nombreEquipo, "UTF-8")}&tipo=${n.plataforma.tipoEquipo}"

    /** Una pasada de sincronización. Devuelve true si el principal pidió pasar el mando a este dispositivo. */
    private fun vuelta(): Boolean {
        val r = encontrar() ?: run { estado = "buscando"; detalle = "No encuentro el dispositivo principal"; return false }
        val p = r.pedir("GET", "/api/relevo/pulso?${quien()}&aldia=$alDia")
        if (p.num("rev") != n.estado.rev || p.num("epoca") != n.epoca) traerEstado(r)
        if (!p.si("listo")) { estado = "espera"; detalle = "El principal todavía está acomodando Mi nube"; return false }
        val mio = n.equipo.leer { it.txt("linaje") }; val suyo = p.txt("linaje")
        if (mio != suyo) { if (mio.isNotEmpty()) aportar(r); n.equipo.cambiar { it["linaje"] = suyo; it["firmaNube"] = "" } }
        if (p.txt("firma") != n.equipo.leer { it.txt("firmaNube") }) { traerNube(r); n.equipo.cambiar { it["firmaNube"] = p.txt("firma") } }
        alDia = System.currentTimeMillis(); n.equipo.cambiar(false) { it["alDia"] = alDia }
        estado = "aldia"; detalle = ""; avance = 0.0
        return p.txt("pasarA") == n.equipoId
    }

    private fun traerEstado(r: Remoto) {
        val e = r.pedir("GET", "/api/relevo/estado")
        if (e.txt("id") != n.equipo.leer { it.hijo("vinculo").txt("id") }) throw Falla(409, "Esa no es tu nube")
        n.estado.poner(e)
    }

    private fun traerNube(r: Remoto) {
        estado = "copiando"
        val base = n.plataforma.miNube; base.mkdirs(); val v = Volumen("nube", base, "Mi nube", "nube", false, "nube")
        @Suppress("UNCHECKED_CAST") val hay = r.pedir("GET", "/api/relevo/lista", espera = 60_000).hijos("hay")
        val quedan = hay.mapTo(HashSet()) { it.txt("p").trimStart('/') }
        val ret = File(v.oculta, "retirados/${System.currentTimeMillis()}")
        fun guarda(f: File) { val g = File(ret, f.relativeTo(base).path); g.parentFile.mkdirs(); if (!f.renameTo(g)) f.deleteRecursively() }
        base.walkBottomUp().onEnter { it.name != OCULTA }.forEach { f -> if (f != base && f.name != OCULTA) { val q = f.relativeTo(base).path.replace(File.separatorChar, '/'); if (q !in quedan) { if (f.isDirectory) f.delete() else guarda(f) } } }
        val faltan = hay.filter { h -> val f = v.ruta(h.txt("p")); if (h.si("d")) { if (f.isFile) guarda(f); f.mkdirs(); false } else !(f.isFile && f.length() == h.num("t") && Math.abs(f.lastModified() - h.num("m")) <= 2000) }
        val total = faltan.sumOf { it.num("t") }; var van = 0L
        if (total > base.usableSpace - 100_000_000) throw Falla(507, "No cabe Mi nube en este dispositivo")
        for (h in faltan) {
            val f = v.ruta(h.txt("p")); detalle = f.name; f.parentFile.mkdirs(); val tmp = File(f.parentFile, ".${Cripto.ficha(6)}.nimbotmp")
            try {
                val c = r.conexion("GET", "/api/archivo?v=nube&p=" + java.net.URLEncoder.encode(h.txt("p"), "UTF-8"), 60_000)
                if (c.responseCode == 404) { c.errorStream?.close(); continue }
                if (c.responseCode != 200) throw IOException("La nube contestó ${c.responseCode}")
                c.inputStream.use { i -> FileOutputStream(tmp).use { o -> val b = ByteArray(128 * 1024); while (true) { if (Thread.interrupted()) throw InterruptedException(); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); van += k; avance = if (total > 0) van.toDouble() / total else 0.0 } } }
                if (tmp.length() != h.num("t")) throw IOException("${f.name} llegó incompleto")
                tmp.setLastModified(h.num("m")); if (f.exists()) guarda(f); if (!tmp.renameTo(f)) throw IOException("No se pudo guardar ${f.name}")
            } finally { tmp.delete() }
        }
        File(v.oculta, "retirados").listFiles()?.forEach { if ((it.name.toLongOrNull() ?: 0) < System.currentTimeMillis() - 30L * 86_400_000) it.deleteRecursively() }
    }

    /**
     * El principal nuevo se retomó desde un disco y no traía los archivos de "Mi nube" que hay aquí:
     * se le mandan los que le falten, en vez de borrar los de aquí.
     */
    private fun aportar(r: Remoto) {
        estado = "copiando"; val base = n.plataforma.miNube; if (!base.isDirectory) return
        val tiene = r.pedir("GET", "/api/relevo/lista", espera = 60_000).hijos("hay").mapTo(HashSet()) { it.txt("p").trimStart('/') }
        base.walkTopDown().onEnter { it.name != OCULTA }.filter { it.isFile && !it.name.endsWith(".nimbotmp") }.forEach { f ->
            val q = f.relativeTo(base).path.replace(File.separatorChar, '/')
            if (q !in tiene) { detalle = f.name; r.subirArchivo(f, "nube", "/" + q.substringBeforeLast('/', ""), f.name, "saltar") }
        }
    }

    /** Este dispositivo pasa a ser el principal. Con [forzar] lo hace aunque el otro no conteste, con la última copia. */
    fun tomarMando(forzar: Boolean) {
        if (n.modo != "relevo") throw Falla(409, "Este dispositivo no es un relevo")
        if (n.estado.leer { it.txt("id") }.isEmpty()) throw Falla(409, "Todavía no termina la primera copia")
        mudando = true
        try {
            hilo?.interrupt()
            synchronized(turno) {
                val r = try { encontrar() } catch (e: Exception) { null }
                if (r == null && !forzar) throw Falla(404, "No encuentro el dispositivo principal", "forzar")
                if (r != null) { estado = "mudando"; r.pedir("POST", "/api/relevo/ceder", obj()); try { vuelta() } catch (e: Exception) { try { r.pedir("POST", "/api/relevo/ceder", obj("no" to true)) } catch (_: Exception) {}; throw e } }
                n.serPrincipal { it["epoca"] = it.num("epoca") + 1; it.remove("pasarA") }
                if (r != null) try { r.pedir("POST", "/api/relevo/entregar", obj("epoca" to n.epoca, "equipo" to n.nombreEquipo, "puerto" to n.puertoSeguro)) } catch (e: Exception) { n.registro("El anterior no confirmó; se enterará solo: $e") }
            }
        } catch (e: Exception) { if (n.modo == "relevo") { mudando = false; abrir() }; throw e }
        finally { mudando = false }
    }
}
