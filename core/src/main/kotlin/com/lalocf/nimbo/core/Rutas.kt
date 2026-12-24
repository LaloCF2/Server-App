package com.lalocf.nimbo.core

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Todo lo que la interfaz puede pedir, y quién puede pedirlo. */
class Rutas(private val n: Nucleo) {
    @Volatile var avisoPuertos = ""
    private class Quien(val tipo: String, val sesion: String)

    // ---- Entrar ----

    private class Intentos { var malos = 0; var hasta = 0L; var ultimo = 0L }
    private val intentos = ConcurrentHashMap<String, Intentos>()
    @Volatile private var codigo: Triple<String, Long, Int>? = null

    private fun frenar(ip: String) {
        val ya = System.currentTimeMillis()
        for (k in listOf(ip, "*")) intentos[k]?.let { if (it.hasta > ya) throw Falla(429, "Demasiados intentos. Espera ${(it.hasta - ya) / 1000 + 1} segundos", "espera") }
    }
    private fun fallo(ip: String) {
        val ya = System.currentTimeMillis()
        for ((k, gratis) in listOf(ip to 5, "*" to 40)) intentos.computeIfAbsent(k) { Intentos() }.let { synchronized(it) {
            if (ya - it.ultimo > 3_600_000) it.malos = 0
            it.ultimo = ya; if (++it.malos >= gratis) it.hasta = ya + minOf(900_000L, 15_000L shl minOf(6, it.malos - gratis)) } }
        if (intentos.size > 2000) intentos.entries.removeAll { ya - it.value.ultimo > 3_600_000 }
    }

    private fun quien(p: Pedido): Quien? {
        if (p.puertoLocal == n.puertoPropio) return if (p.ip.isLoopbackAddress && Cripto.igual(p.galletas["nimbo_local"] ?: p.cab["x-nimbo-local"] ?: "", n.fichaLocal)) Quien("local", "local") else null
        if (n.modo != "principal") return null
        val port = p.cab["authorization"]?.removePrefix("Bearer ")
        if (port != null && Cripto.igual(port, n.estado.leer { it.txt("fichaRelevo") }.ifEmpty { Cripto.ficha() })) return if (p.seguro) Quien("relevo", "relevo") else null
        val f = port ?: p.galletas["nimbo"] ?: return null
        val h = Cripto.sha(f)
        val s = n.estado.leer { e -> e.hijos("sesiones").find { it.txt("hash") == h }?.let { LinkedHashMap(it) } } ?: return null
        val ya = System.currentTimeMillis()
        if (ya - s.num("vista") > 300_000 || s.txt("ip") != p.ip.hostAddress) n.estado.cambiar(false) { e -> e.hijos("sesiones").find { it.txt("hash") == h }?.let { it["vista"] = ya; it["ip"] = p.ip.hostAddress } }
        if (!s.si("ok", true)) return Quien("espera", s.txt("id"))
        return Quien("sesion", s.txt("id"))
    }

    private fun entrar(p: Pedido): Respuesta {
        val ip = p.ip.hostAddress ?: "?"; frenar(ip); val j = p.json; val cod = j.txt("codigo").filter { it.isDigit() }
        var porCodigo = false
        if (cod.isNotEmpty()) {
            val c = codigo
            if (c == null || c.second < System.currentTimeMillis() || !Cripto.igual(c.first, cod)) {
                fallo(ip); if (c != null) codigo = if (c.third >= 4) null else Triple(c.first, c.second, c.third + 1)
                throw Falla(401, "Ese código no sirve o ya venció")
            }
            codigo = null; porCodigo = true
        } else if (!n.claveBuena(j.txt("clave"))) { fallo(ip); throw Falla(401, "La contraseña no es correcta") }
        intentos.remove(ip)
        val nombre = j.txt("nombre").trim().take(40).ifEmpty { agente(p.cab["user-agent"] ?: "") }
        if (j.si("relevo")) {
            if (porCodigo || !p.seguro) throw Falla(403, "Para un relevo hace falta la contraseña")
            n.anotar("entrada", "$nombre se agregó como relevo")
            return Respuesta.json(obj("ficha" to n.estado.leer { it["fichaRelevo"] }, "id" to n.idNube, "nombre" to n.estado.leer { it["nombre"] }))
        }
        val ficha = Cripto.ficha(); val ya = System.currentTimeMillis()
        val aprobar = !porCodigo && n.estado.leer { it.hijo("ajustes").si("aprobar") && it.hijos("sesiones").isNotEmpty() }
        n.estado.cambiar { e -> e.hijos("sesiones").let { l ->
            l.add(obj("id" to Cripto.hex(Cripto.bytes(6)), "hash" to Cripto.sha(ficha), "nombre" to nombre, "app" to j.si("app"), "creada" to ya, "vista" to ya, "ip" to ip, "ok" to !aprobar))
            while (l.size > 60) l.remove(l.minByOrNull { it.num("vista") }) } }
        n.anotar("entrada", if (aprobar) "$nombre quiere entrar y espera tu permiso" else "$nombre entró a tu nube")
        return Respuesta.json(obj("ficha" to if (j.si("app")) ficha else "", "id" to n.idNube, "nombre" to n.estado.leer { it["nombre"] }, "espera" to aprobar)).con("Set-Cookie", galleta(p, ficha)).also { visita(ip, "entro", p.cab["user-agent"]) }
    }
    private fun galleta(p: Pedido, f: String) = "nimbo=$f; Path=/; HttpOnly; SameSite=Strict; Max-Age=${if (f.isEmpty()) 0 else 31_536_000}" + if (p.seguro) "; Secure" else ""

    private fun agente(a: String): String {
        val so = when { "iPhone" in a -> "iPhone"; "iPad" in a -> "iPad"; "Android" in a -> if ("Mobile" in a) "Android" else "Tablet Android"; "Windows" in a -> "Windows"; "Mac OS" in a -> "Mac"; "CrOS" in a -> "Chromebook"; "Linux" in a -> "Linux"; else -> "Un dispositivo" }
        val nav = when { "Edg" in a -> "Edge"; "SamsungBrowser" in a -> "Samsung Internet"; "OPR" in a -> "Opera"; "Firefox" in a || "FxiOS" in a -> "Firefox"; "Chrome" in a || "CriOS" in a -> "Chrome"; "Safari" in a -> "Safari"; else -> "" }
        return if (nav.isEmpty()) so else "$nav en $so"
    }

    // ---- Entrada general ----

    fun atender(p: Pedido): Respuesta {
        val propio = p.puertoLocal == n.puertoPropio
        if (!p.ruta.startsWith("/api/")) return web(p, propio)
        if (p.metodo != "GET" && p.metodo != "HEAD" && p.cab["x-nimbo"] != "1") throw Falla(403, "Petición rechazada")
        val r = p.ruta.removePrefix("/api/")
        if (!propio && n.modo != "principal") throw Falla(503, "Esta nube se mudó", "mudada")
        if (r == "hola") return Respuesta.json(n.hola())
        if (!propio && !p.seguro && !n.estado.leer { it.hijo("ajustes").si("http") }) throw Falla(403, "Entra por la conexión segura", "seguro")
        val q = quien(p)
        if (r == "yo") return Respuesta.json(yo(q))
        if (r == "entrar" && !propio) return entrar(p)
        if (r == "salir") { if (q != null) n.estado.cambiar { e -> e.hijos("sesiones").removeAll { it.txt("id") == q.sesion } }; return Respuesta.ok().con("Set-Cookie", galleta(p, "")) }
        if (q == null) throw Falla(401, "Escribe tu contraseña", "entrar")
        if (q.tipo == "espera") throw Falla(403, "Falta que apruebes este dispositivo desde otro donde ya entraste", "espera")
        if (r.startsWith("local/")) { if (q.tipo != "local") throw Falla(403, "Eso solo se hace en el dispositivo"); return local(p, r.removePrefix("local/")) }
        if (n.modo != "principal") throw Falla(503, "Este dispositivo no es el principal", "modo")
        if (r.startsWith("relevo/")) { if (q.tipo != "relevo") throw Falla(403, "Solo para relevos"); return relevo(p, r.removePrefix("relevo/")) }
        if (q.tipo == "relevo" && r !in setOf("archivo", "subir")) throw Falla(403, "Un relevo no puede hacer eso")
        return if (p.metodo == "GET" || p.metodo == "HEAD") leer(p, r, q) else escribir(p, r, q)
    }

    private fun yo(q: Quien?) = obj("dentro" to (q != null && q.tipo != "espera"), "espera" to (q?.tipo == "espera"), "tipo" to q?.tipo, "sesion" to q?.sesion, "modo" to n.modo,
        "nombre" to n.estado.leer { it["nombre"] }, "equipo" to n.nombreEquipo, "tipoEquipo" to n.plataforma.tipoEquipo, "version" to VERSION, "ligero" to n.plataforma.gamaBaja, "color" to n.estado.leer { it.hijo("ajustes")["color"] }, "propio" to n.estado.leer { it.hijo("ajustes")["propio"] }, "compu" to (n.plataforma.tipoEquipo == "compu"))

    // ---- Quién ha intentado entrar por la web y hasta dónde llegó ----

    private class Visita(var paso: String, var quien: String, var f: Long)
    private val visitas = ConcurrentHashMap<String, Visita>()
    private fun visita(ip: String, paso: String, agente: String?) {
        val v = visitas.computeIfAbsent(ip) { Visita(paso, "", 0) }; v.f = System.currentTimeMillis()
        // El navegador revisa el certificado y corta varias veces: eso no borra que la página ya haya abierto.
        if (paso != "aviso" || v.paso == "puerta") v.paso = paso
        if (agente != null) v.quien = agente(agente)
        if (visitas.size > 200) visitas.entries.minByOrNull { it.value.f }?.let { visitas.remove(it.key) }
    }
    fun avisoCertificado(ip: String) = visita(ip, "aviso", null)

    private fun revision(): Obj {
        val prueba = Red.direcciones().filter { it.second == "casa" }.map { (ip, _) ->
            fun abre(p: Int) = try { java.net.Socket().use { it.connect(java.net.InetSocketAddress(ip, p), 1500); true } } catch (e: java.io.IOException) { false }
            obj("ip" to ip, "ok" to (abre(n.puertoClaro) && abre(n.puertoSeguro)))
        }
        return obj("aviso" to avisoPuertos, "prueba" to prueba, "visitas" to visitas.entries.sortedByDescending { it.value.f }.take(12).map { (ip, v) -> obj("ip" to ip, "paso" to v.paso, "quien" to v.quien, "f" to v.f) }, "http" to n.estado.leer { it.hijo("ajustes").si("http") }, "claro" to n.puertoClaro, "puerto" to n.puertoSeguro, "nombre" to n.nombreLocal)
    }

    // ---- Interfaz ----

    private val web = ConcurrentHashMap<String, Triple<ByteArray, ByteArray?, String>>()
    private val CSP = "default-src 'self'; img-src 'self' blob: data:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; object-src 'self'; frame-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"

    private fun web(p: Pedido, propio: Boolean): Respuesta {
        // Alguien escribió http:// en el puerto cifrado: se le manda al lugar correcto en vez de dejarlo colgado.
        if (!propio && !p.seguro && p.puertoLocal == n.puertoSeguro) return Respuesta(301, "text/plain").con("Location", "https://" + (p.cab["host"]?.takeIf { Regex("[A-Za-z0-9.:-]+").matches(it) } ?: "nimbo.local:${n.puertoSeguro}") + "/").apply { bytes = ByteArray(0) }
        if (!propio && p.ruta == "/") visita(p.ip.hostAddress ?: "", if (p.seguro) "pagina" else "puerta", p.cab["user-agent"])
        if (p.metodo != "GET" && p.metodo != "HEAD") throw Falla(404, "No existe")
        var r = if (p.ruta == "/" || '.' !in p.ruta.substringAfterLast('/')) "/index.html" else p.ruta
        if (!propio && !p.seguro && r == "/index.html" && !n.estado.leer { it.hijo("ajustes").si("http") }) r = "/puerta.html"
        if (".." in r || !Regex("/[A-Za-z0-9_./-]+").matches(r)) throw Falla(404, "No existe")
        val t = web[r] ?: (javaClass.getResourceAsStream("/web$r") ?: throw Falla(404, "No existe")).use { it.readBytes() }.let { b ->
            val m = Clase.mime(r); Triple(b, if (m.startsWith("text/") || "javascript" in m || "svg" in m) ServidorHttp.gzip(b) else null, "\"${Cripto.hex(Cripto.sha(b)).take(16)}\"").also { web[r] = it } }
        if (p.cab["if-none-match"] == t.third) return Respuesta(304, Clase.mime(r)).con("ETag", t.third).con("Cache-Control", "no-cache")
        val gz = t.second != null && p.cab["accept-encoding"]?.contains("gzip") == true
        return Respuesta.datos(if (gz) t.second!! else t.first, if (r.endsWith(".webmanifest")) "application/manifest+json" else Clase.mime(r)).con("ETag", t.third).con("Vary", "Accept-Encoding")
            .con("Cache-Control", if (r.endsWith(".woff2")) "public, max-age=31536000" else "no-cache").con("Content-Security-Policy", CSP)
            .also { if (gz) it.con("Content-Encoding", "gzip") }
    }

    // ---- Leer ----

    private val enMini = java.util.concurrent.Semaphore(if (n.plataforma.gamaBaja) 1 else 3)

    private fun leer(p: Pedido, r: String, q: Quien): Respuesta = when (r) {
        "pulso" -> { vivos[q.sesion] = System.currentTimeMillis(); Respuesta.json(obj("rev" to n.estado.rev, "indice" to n.indice.version, "tareas" to n.tareas.json(),
            "discos" to (n.discos.todos().map { it.id + n.indice.listo(it.id) } + n.discos.sueltos.map { it.f.huella }).joinToString(","),
            "congelado" to (n.congelado > System.currentTimeMillis()), "para" to paraMi(q.sesion), "esperan" to n.estado.leer { e -> e.hijos("sesiones").filter { !it.si("ok", true) }.map { obj("id" to it["id"], "nombre" to it["nombre"], "ip" to it["ip"]) } })) }
        "inicio" -> Respuesta.json(n.discos.json().also { d ->
            d["favoritos"] = n.estado.leer { e -> lista(e.hijos("favoritos").map { LinkedHashMap(it) }) }.onEach { marca(it) }
            d["recientes"] = n.estado.leer { e -> lista(e.hijos("recientes").map { LinkedHashMap(it) }) }.filter { marca(it) }.take(16)
            d["nuevas"] = n.indice.galeria(setOf("foto", "video"), 0, 12, "")["hay"]
            d["nombre"] = n.estado.leer { it["nombre"] }; d["equipo"] = n.nombreEquipo; d["tipoEquipo"] = n.plataforma.tipoEquipo
            d["relevos"] = relevos(); d["salud"] = n.plataforma.salud(); d["atrasado"] = n.atrasado?.let { obj("equipo" to it["equipo"], "fecha" to it["fecha"]) }; d["aviso"] = avisoPuertos
        })
        "discos" -> Respuesta.json(n.discos.json())
        "lista" -> Respuesta.json(n.archivos.lista(p["v"], p["p"]))
        "archivo" -> archivo(p, q)
        "mini" -> mini(p)
        "subir" -> Respuesta.json(obj("tengo" to n.archivos.vaPor(p["v"], p["id"])))
        "texto" -> Respuesta.json(n.archivos.leerTexto(p["v"], p["p"]))
        "buscar" -> Respuesta.json(obj("hay" to n.indice.buscar(p["q"], p["c"], p["v"], 200, p["min"].toLongOrNull() ?: 0, p["desde"].toLongOrNull() ?: 0)))
        "galeria" -> Respuesta.json(n.indice.galeria(p["c"].split(',').toSet(), p["desde"].toIntOrNull() ?: 0, (p["cuantos"].toIntOrNull() ?: 200).coerceIn(1, 1000), p["v"]))
        "grandes" -> Respuesta.json(obj("hay" to n.indice.grandes(p["v"], 60)))
        "pesos" -> Respuesta.json(obj("hay" to n.indice.carpetas(p["v"], p["p"].ifEmpty { "/" })))
        "papelera" -> Respuesta.json(obj("hay" to n.archivos.papelera(), "dias" to n.estado.leer { it.hijo("ajustes").num("papelera", 30) }))
        "zip" -> { val ps = Json.leer(p["ps"]) as? List<*> ?: throw Falla(400, "Elige qué descargar"); val l = ps.filterIsInstance<String>(); n.discos.pedir(p["v"])
            Respuesta.flujo("application/zip") { o -> n.archivos.zipAl(p["v"], l, o) }.con("Content-Disposition", dispo("attachment", (if (l.size == 1) l[0].substringAfterLast('/').ifEmpty { "disco" } else "Nimbo") + ".zip")) }
        "tareas" -> Respuesta.json(obj("hay" to n.tareas.json()))
        "resultado" -> Respuesta.json(obj("hay" to (n.tareas.ver(p["id"])?.resultado ?: throw Falla(404, "Ese resultado ya no está"))))
        "revision" -> Respuesta.json(revision())
        "hoy" -> Respuesta.json(obj("hay" to n.indice.unDiaComoHoy()))
        "limpieza" -> Respuesta.json(n.archivos.limpieza())
        "versiones" -> Respuesta.json(obj("hay" to n.archivos.versiones(p["v"], p["p"])))
        "version" -> Respuesta.json(obj("texto" to n.archivos.version(p["v"], p["p"], p["f"].toLongOrNull() ?: 0)))
        "pendientes" -> Respuesta.json(obj("hay" to n.estado.leer { e -> lista(e.hijos("pendientes").map { LinkedHashMap(it) }) }))
        "vivos" -> Respuesta.json(obj("hay" to cercanos(q.sesion)))
        "albumes" -> Respuesta.json(obj("hay" to n.estado.leer { e -> e.hijos("albumes").map { a -> obj("id" to a["id"], "nombre" to a["nombre"], "cuantos" to a.hijos("hay").size, "hay" to a.hijos("hay").map { LinkedHashMap(it) }) } }.map { a ->
            @Suppress("UNCHECKED_CAST") val l = a["hay"] as List<Obj>; a["portada"] = l.firstOrNull { marca(it) && it.txt("c") in setOf("foto", "video") }; a.remove("hay"); a }))
        "album" -> { val a = n.estado.leer { e -> e.hijos("albumes").find { it.txt("id") == p["id"] }?.let { a -> a.txt("nombre") to a.hijos("hay").map { LinkedHashMap(it) } } } ?: throw Falla(404, "Ese álbum ya no existe")
            Respuesta.json(obj("nombre" to a.first, "hay" to a.second.filter { marca(it) }, "faltan" to a.second.count { it["hay"] == false })) }
        "boveda" -> Respuesta.json(n.boveda.situacion(q.sesion))
        "boveda/archivo" -> { val (i, r) = n.boveda.leer(q.sesion, p["id"]); r.con("Content-Disposition", dispo(if (p["bajar"] == "1") "attachment" else "inline", i.txt("n"))).con("Cache-Control", "no-store").also { if (Clase.ext(i.txt("n")) != "pdf") it.con("Content-Security-Policy", "sandbox; default-src 'none'; media-src 'self'; img-src 'self' data:") } }
        "boveda/mini" -> Respuesta.datos(n.boveda.mini(q.sesion, p["id"]) ?: throw Falla(404, "Sin miniatura"), "image/jpeg").con("Cache-Control", "no-store")
        "notas" -> Respuesta.json(obj("hay" to n.estado.leer { e -> lista(e.hijos("notas").map { LinkedHashMap(it) }) }))
        "copias" -> Respuesta.json(obj("hay" to n.estado.leer { e -> lista(e.hijos("copias").map { LinkedHashMap(it) }) }))
        "accesos" -> Respuesta.json(obj("yo" to q.sesion, "sesiones" to n.estado.leer { e -> e.hijos("sesiones").sortedByDescending { it.num("vista") }.map { s -> LinkedHashMap(s).also { it.remove("hash") } } }, "relevos" to relevos(),
            "actividad" to n.estado.leer { e -> lista(e.hijos("actividad").take(60).map { LinkedHashMap(it) }) }))
        "ajustes" -> Respuesta.json(obj("ajustes" to n.estado.leer { LinkedHashMap(it.hijo("ajustes")) }, "nombre" to n.estado.leer { it["nombre"] }, "equipo" to n.nombreEquipo, "interno" to n.equipo.leer { it.si("interno") }, "puedeInterno" to (n.plataforma.interno != null), "version" to VERSION))
        "direcciones" -> Respuesta.json(direcciones())
        "salud" -> Respuesta.json(n.plataforma.salud().also { it["encendido"] = System.currentTimeMillis() - n.inicio; it["archivos"] = n.discos.todos().sumOf { v -> n.indice.porClase(v.id).size }; it["aviso"] = avisoPuertos })
        "velocidad" -> { val t = (p["mb"].toIntOrNull() ?: 8).coerceIn(1, 64); Respuesta.flujo("application/octet-stream") { o -> val b = Cripto.bytes(256 * 1024); repeat(t * 4) { o.write(b) } }.con("Cache-Control", "no-store") }
        else -> throw Falla(404, "No existe")
    }

    private fun marca(m: Any?): Boolean { @Suppress("UNCHECKED_CAST") val o = m as Obj; val v = n.discos.buscar(o.txt("v")); val f = try { v?.ruta(o.txt("p")) } catch (_: Falla) { null }
        val hay = f?.exists() == true; o["hay"] = hay; o["d"] = if (hay) f!!.isDirectory else o.si("d"); o["n"] = o.txt("p").substringAfterLast('/').ifEmpty { v?.nombre ?: "" }; o["c"] = if (o.si("d")) "carpeta" else Clase.de(o.txt("p")); if (hay && f!!.isFile) { o["t"] = f.length(); o["m"] = f.lastModified() }; return hay }

    private fun relevos() = n.estado.leer { e -> e.hijo("relevos").map { (k, v) -> @Suppress("UNCHECKED_CAST") LinkedHashMap(v as Map<String, Any?>).also { it["id"] = k } } }

    private fun dispo(como: String, nom: String) = "$como; filename=\"${nom.replace(Regex("[^ -~]|[\"\\\\]"), "_")}\"; filename*=UTF-8''${java.net.URLEncoder.encode(nom, "UTF-8").replace("+", "%20")}"

    private fun archivo(p: Pedido, q: Quien): Respuesta {
        val f = n.discos.pedir(p["v"]).ruta(p["p"]); if (!f.isFile) throw Falla(404, "Ese archivo ya no existe")
        val r = Respuesta.archivo(f, Clase.mimeSeguro(f.name)).con("Content-Disposition", dispo(if (p["bajar"] == "1") "attachment" else "inline", f.name)).con("Cache-Control", "private, no-cache")
        if (Clase.ext(f.name) != "pdf") r.con("Content-Security-Policy", "sandbox; default-src 'none'; style-src 'unsafe-inline'; media-src 'self'; img-src 'self' data:")
        return r
    }

    private fun mini(p: Pedido): Respuesta {
        val f = n.discos.pedir(p["v"]).ruta(p["p"]); if (!f.isFile) throw Falla(404, "No está")
        val lado = if ((p["s"].toIntOrNull() ?: 0) > 400) 960 else 320
        val k = Cripto.sha("${p["v"]}|${p["p"]}|${f.length()}|${f.lastModified()}|$lado"); val d = File(n.plataforma.cache, "mini/${k.take(2)}"); val g = File(d, k)
        if (!g.isFile) {
            enMini.acquire()
            try { if (!g.isFile) { val b = try { n.plataforma.miniatura(f, Clase.de(f.name), lado) } catch (e: Throwable) { n.registro("Miniatura de ${f.name}: $e"); null }; d.mkdirs(); val t = File(d, "$k.tmp${Thread.currentThread().id}"); t.writeBytes(b ?: ByteArray(0)); t.renameTo(g); limpiarMinis() } } finally { enMini.release() }
        }
        if (g.length() == 0L) throw Falla(404, "Sin miniatura")
        val b = g.readBytes()
        return Respuesta.datos(b, if (b[0].toInt() == 0x89.toByte().toInt()) "image/png" else "image/jpeg").con("Cache-Control", "private, max-age=604800")
    }
    private val cuenta = java.util.concurrent.atomic.AtomicInteger()
    private fun limpiarMinis() {
        if (cuenta.incrementAndGet() % 500 != 0) return
        val l = File(n.plataforma.cache, "mini").walk().filter { it.isFile }.toList(); var s = l.sumOf { it.length() }; val tope = if (n.plataforma.gamaBaja) 80_000_000L else 400_000_000L
        if (s > tope) for (x in l.sortedBy { it.lastModified() }) { s -= x.length(); x.delete(); if (s < tope * 3 / 4) break }
    }

    fun direcciones(): Obj {
        val l = lista()
        n.nombreLocal.let { if (it.isNotEmpty()) l.add(obj("url" to "http://$it.local:${n.puertoClaro}", "tipo" to "nombre")) }
        for ((ip, t) in Red.direcciones()) l.add(obj("url" to if (t == "fuera") "https://$ip:${n.puertoSeguro}" else "http://$ip:${n.puertoClaro}", "ip" to ip, "seguro" to "https://$ip:${n.puertoSeguro}", "tipo" to t))
        return obj("hay" to l, "huella" to n.huella, "claro" to n.puertoClaro, "puerto" to n.puertoSeguro)
    }

    // ---- Cambiar ----

    @Suppress("UNCHECKED_CAST")
    private fun rutasDe(j: Obj): List<String> = (j["ps"] as? List<*>)?.filterIsInstance<String>()?.ifEmpty { null } ?: throw Falla(400, "Elige al menos un archivo")

    @Suppress("UNCHECKED_CAST")
    private fun escribir(p: Pedido, r: String, q: Quien): Respuesta {
        if (r == "subir") return Respuesta.json(n.archivos.subir(p["v"], p["p"], p["n"], p["id"], p["off"].toLongOrNull() ?: 0, p["total"].toLongOrNull() ?: 0, p["m"].toLongOrNull() ?: 0, p["modo"], p.cuerpo))
        if (r == "velocidad") { val b = ByteArray(128 * 1024); var t = 0L; while (true) { val k = p.cuerpo.read(b); if (k < 0) break; t += k }; return Respuesta.json(obj("bytes" to t)) }
        val j = p.json; val v = j.txt("v"); val ru = j.txt("p")
        fun tarea(t: Tarea?) = Respuesta.json(obj("ok" to true, "tarea" to t?.id))
        when (r) {
            "carpeta" -> return Respuesta.json(obj("p" to n.archivos.carpeta(v, ru, j.txt("n"))))
            "renombrar" -> return Respuesta.json(obj("p" to n.archivos.renombrar(v, ru, j.txt("n"))))
            "mover", "copiar" -> return tarea(n.archivos.trasladar(v, rutasDe(j), j.txt("v2"), j.txt("p2"), r == "mover"))
            "borrar" -> return Respuesta.json(obj("ids" to n.archivos.borrar(v, rutasDe(j), j.si("definitivo"))))
            "restaurar" -> return Respuesta.json(obj("p" to n.archivos.restaurar(v, j.txt("id"))))
            "vaciar" -> n.archivos.vaciar(v.ifEmpty { null }, j.txt("id").ifEmpty { null })
            "comprimir" -> return tarea(n.archivos.comprimir(v, rutasDe(j), j.txt("n")))
            "extraer" -> return tarea(n.archivos.extraer(v, ru))
            "texto" -> return Respuesta.json(n.archivos.guardarTexto(v, ru, j.txt("texto"), j.num("m"), j.si("latin")))
            "traer" -> return tarea(n.archivos.traer(j.txt("enlace"), v, ru))
            "ordenar" -> return Respuesta.json(n.archivos.ordenar(v, ru, j.txt("por"), j.si("prueba")))
            "desordenar" -> return Respuesta.json(obj("cuantos" to n.archivos.deshacerOrden(v, j.hijos("hechos"))))
            "repetidos" -> return tarea(n.tareas.lanzar("Buscar repetidos") { t -> n.indice.repetidos(t) })
            "cancelar" -> n.tareas.ver(j.txt("id"))?.cancelada = true
            "releer" -> { n.discos.refrescar(); n.indice.revisar(true) }
            "limpiar" -> return Respuesta.json(obj("cuantos" to n.archivos.limpiar((j["que"] as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet())))
            "huella" -> return tarea(n.archivos.huella(v, ru))
            "enviar" -> enviar(j, q)
            "pendiente" -> n.estado.cambiar { e -> val l = e.hijos("pendientes"); val id = j.txt("id")
                when { j.si("borrar") -> l.removeAll { it.txt("id") == id }; j.si("hechos") -> l.removeAll { it.si("ok") }
                    id.isNotEmpty() -> l.find { it.txt("id") == id }?.let { x -> if ("ok" in j) x["ok"] = j.si("ok"); if ("t" in j) x["t"] = j.txt("t").take(500) }
                    j.txt("t").isNotBlank() -> { l.add(0, obj("id" to Cripto.ficha(6), "t" to j.txt("t").trim().take(500), "ok" to false, "f" to System.currentTimeMillis())); while (l.size > 300) l.removeAt(l.size - 1) } } }
            "color" -> { val c = j.txt("c"); if (c.isNotEmpty() && c !in setOf("foto", "video", "musica", "doc", "codigo", "zip", "app", "otro")) throw Falla(400, "Ese color no existe")
                n.estado.cambiar { e -> val k = "$v|${n.discos.pedir(v).let { d -> d.relativa(d.ruta(ru)) }}"; if (c.isEmpty()) e.hijo("colores").remove(k) else e.hijo("colores")[k] = c } }
            "album" -> { val id = j.txt("id"); val hay = (j["hay"] as? List<*>)?.filterIsInstance<Map<String, Any?>>()?.map { obj("v" to it["v"], "p" to it["p"]) } ?: emptyList()
                fun mismo(a: Obj, b: Obj) = a.txt("v") == b.txt("v") && a.txt("p") == b.txt("p")
                val nuevo = n.estado.cambiar { e -> val l = e.hijos("albumes"); val a = l.find { it.txt("id") == id }
                    when (j.txt("que")) {
                        "crear" -> { val x = obj("id" to Cripto.ficha(6), "nombre" to j.txt("n").trim().take(60).ifEmpty { "Álbum" }, "hay" to lista(hay)); l.add(0, x); x.txt("id") }
                        "borrar" -> { l.removeAll { it.txt("id") == id }; "" }
                        "nombre" -> { a?.set("nombre", j.txt("n").trim().take(60).ifEmpty { a.txt("nombre") }); id }
                        "agregar" -> { if (a == null) throw Falla(404, "Ese álbum ya no existe"); val h = a.hijos("hay"); hay.forEach { x -> if (h.none { mismo(it, x) }) h.add(x) }; id }
                        "quitar" -> { a?.hijos("hay")?.removeAll { x -> hay.any { mismo(it, x) } }; id }
                        else -> throw Falla(400, "No entendí") } }
                return Respuesta.json(obj("id" to nuevo)) }
            "boveda" -> { val b = n.boveda; val ids = (j["ids"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(); val fr = "boveda" + (p.ip.hostAddress ?: "")
                when (j.txt("que")) {
                    "crear" -> b.crear(q.sesion, j.txt("clave"))
                    "abrir" -> { frenar(fr); if (!b.abrir(q.sesion, j.txt("clave"))) { fallo(fr); throw Falla(401, "Esa no es la clave de la bóveda") }; intentos.remove(fr) }
                    "cerrar" -> b.cerrar(q.sesion)
                    "meter" -> return tarea(b.meter(q.sesion, v, rutasDe(j)))
                    "sacar" -> return tarea(b.sacar(q.sesion, ids, j.txt("v2"), j.txt("p2")))
                    "borrar" -> b.borrar(q.sesion, ids)
                    "clave" -> { frenar(fr); if (!b.cambiar(q.sesion, j.txt("vieja"), j.txt("clave"))) { fallo(fr); throw Falla(401, "La clave actual no es correcta") } }
                    else -> throw Falla(400, "No entendí") } }
            "favorito" -> n.estado.cambiar { e -> val l = e.hijos("favoritos"); if (!l.removeAll { it.txt("v") == v && it.txt("p") == ru }) l.add(obj("v" to v, "p" to ru, "d" to j.si("d"))) }
            "reciente" -> n.estado.cambiar(false) { e -> val l = e.hijos("recientes"); l.removeAll { it.txt("v") == v && it.txt("p") == ru }; l.add(0, obj("v" to v, "p" to ru, "f" to System.currentTimeMillis())); while (l.size > 40) l.removeAt(l.size - 1) }
            "nota" -> n.estado.cambiar { e -> val l = e.hijos("notas"); val id = j.txt("id")
                if (j.si("borrar")) l.removeAll { it.txt("id") == id } else { val t = j.txt("texto").take(200_000); val x = l.find { it.txt("id") == id }
                    if (x != null) { x["texto"] = t; x["f"] = System.currentTimeMillis() } else { l.add(0, obj("id" to Cripto.ficha(6), "texto" to t, "f" to System.currentTimeMillis())); while (l.size > 200) l.removeAt(l.size - 1) } } }
            "copia" -> { val id = j.txt("id")
                if (j.si("borrar")) n.estado.cambiar { e -> e.hijos("copias").removeAll { it.txt("id") == id } }
                else if (j.si("correr")) return tarea(n.copias.correr(id))
                else { val a = n.discos.pedir(j.txt("v1")).ruta(j.txt("p1")); val b = n.discos.pedir(j.txt("v2")).ruta(j.txt("p2"))
                    if (!a.isDirectory) throw Falla(404, "La carpeta de origen no existe")
                    if ((a.path + "/").startsWith(b.path + "/") || (b.path + "/").startsWith(a.path + "/")) throw Falla(400, "El origen y el destino no pueden estar uno dentro del otro")
                    if (b.exists() && (b.list()?.any { it != OCULTA } == true)) throw Falla(409, "La carpeta de destino debe estar vacía, porque quedará idéntica al origen")
                    b.mkdirs(); val x = obj("id" to Cripto.ficha(6), "v1" to j["v1"], "p1" to j["p1"], "v2" to j["v2"], "p2" to j["p2"], "cada" to j.txt("cada", "dia"), "ultima" to 0)
                    n.estado.cambiar { it.hijos("copias").add(x) }; return tarea(n.copias.correr(x.txt("id"))) } }
            "disco" -> when (j.txt("que")) {
                "agregar" -> { val d = n.discos.agregar(j.txt("huella"), j.txt("nombre")); n.anotar("disco", "Agregaste el disco ${d.nombre}"); return Respuesta.json(obj("id" to d.id)) }
                "olvidar" -> { if (v == "nube") throw Falla(400, "Mi nube no se puede quitar"); n.discos.olvidar(v) }
                "soltar" -> n.discos.soltar(v)
                "nombre" -> { n.estado.cambiar { e -> (e.hijo("discos")[v] as? Obj ?: throw Falla(404, "Ese disco no existe"))["nombre"] = j.txt("n").trim().take(40).ifEmpty { throw Falla(400, "Escribe un nombre") } }; n.discos.refrescar() }
                "llevaNube" -> n.estado.cambiar { e -> (e.hijo("discos")[v] as? Obj ?: throw Falla(404, "Ese disco no existe"))["llevaNube"] = j.si("si") }
                "retomar" -> { if (q.tipo != "local") throw Falla(403, "Hazlo desde el dispositivo donde está el disco"); frenar("disco"); try { n.retomar(j.txt("huella"), j.txt("clave")) } catch (e: Falla) { if (e.codigo == 401) fallo("disco"); throw e } }
                else -> throw Falla(400, "No entendí")
            }
            "sesion" -> { val id = j.txt("id")
                when (j.txt("que")) { "sacar" -> n.estado.cambiar { e -> e.hijos("sesiones").removeAll { it.txt("id") == id } }
                    "aprobar" -> n.estado.cambiar { e -> e.hijos("sesiones").find { it.txt("id") == id }?.set("ok", true) }
                    "todas" -> n.estado.cambiar { e -> e.hijos("sesiones").removeAll { it.txt("id") != q.sesion } }
                    "nombre" -> n.estado.cambiar { e -> e.hijos("sesiones").find { it.txt("id") == id }?.set("nombre", j.txt("n").take(40)) } } }
            "relevos" -> when (j.txt("que")) {
                "pasar" -> n.estado.cambiar { it["pasarA"] = j.txt("id") }
                "nopasar" -> n.estado.cambiar { it.remove("pasarA") }
                "sacar" -> n.estado.cambiar { it.hijo("relevos").remove(j.txt("id")); it["fichaRelevo"] = Cripto.ficha() }
            }
            "codigo" -> { val c = (100_000 + java.security.SecureRandom().nextInt(900_000)).toString(); codigo = Triple(c, System.currentTimeMillis() + 300_000, 0); return Respuesta.json(direcciones().also { it["codigo"] = c; it["vence"] = System.currentTimeMillis() + 300_000 }) }
            "clave" -> { val ip = "clave" + (p.ip.hostAddress ?: ""); frenar(ip); if (!n.claveBuena(j.txt("vieja"))) { fallo(ip); throw Falla(401, "La contraseña actual no es correcta") }; n.exigirClave(j.txt("nueva"))
                n.ponerClave(j.txt("nueva")); n.estado.cambiar { e -> e.hijos("sesiones").removeAll { it.txt("id") != q.sesion }; e["fichaRelevo"] = Cripto.ficha() }; n.anotar("clave", "Cambiaste la contraseña") }
            "ajustes" -> { val a = j["ajustes"] as? Obj ?: obj(); val si = setOf("papelera", "http", "aprobar", "anfitrion", "color", "propio", "cuidar")
                n.estado.cambiar { e -> a.forEach { (k, x) -> if (k in si) e.hijo("ajustes")[k] = x }; j.txt("nombre").trim().take(40).let { if (it.isNotEmpty()) e["nombre"] = it } }
                if ("interno" in j || "equipo" in j) { n.equipo.cambiar { e -> if ("interno" in j) e["interno"] = j.si("interno"); if ("equipo" in j) e["nombre"] = j.txt("equipo").trim().take(40) }; n.discos.refrescar(); n.indice.revisar() } }
            else -> throw Falla(404, "No existe")
        }
        return Respuesta.ok()
    }

    // ---- Mandar algo a la pantalla de otro de tus dispositivos ----

    private val vivos = ConcurrentHashMap<String, Long>()
    private val buzones = ConcurrentHashMap<String, java.util.concurrent.ConcurrentLinkedQueue<Obj>>()
    private fun paraMi(s: String): List<Obj> { val b = buzones[s] ?: return emptyList(); return generateSequence { b.poll() }.toList() }
    private fun cercanos(yo: String): List<Obj> { val ya = System.currentTimeMillis(); val l = n.estado.leer { e -> e.hijos("sesiones").associate { it.txt("id") to it.txt("nombre") } }
        return vivos.filter { it.key != yo && ya - it.value < 60_000 && (it.key == "local" || it.key in l) }.map { obj("id" to it.key, "nombre" to (l[it.key] ?: n.nombreEquipo)) } }
    private fun enviar(j: Obj, q: Quien) {
        val a = j.txt("a"); if (cercanos(q.sesion).none { it.txt("id") == a }) throw Falla(404, "Ese dispositivo ya no tiene Nimbo abierto")
        val de = if (q.tipo == "local") n.nombreEquipo else n.estado.leer { e -> e.hijos("sesiones").find { it.txt("id") == q.sesion }?.txt("nombre") ?: "" }
        val m = obj("de" to de, "texto" to j.txt("texto").take(20_000)); if (j.txt("p").isNotEmpty()) { m["v"] = j.txt("v"); m["p"] = j.txt("p"); if (!marca(m)) throw Falla(404, "Ese archivo ya no existe") }
        buzones.computeIfAbsent(a) { java.util.concurrent.ConcurrentLinkedQueue() }.let { it.add(m); while (it.size > 20) it.poll() }
    }

    // ---- Lo que un relevo le pide al principal ----

    private fun relevo(p: Pedido, r: String): Respuesta = when (r) {
        "pulso" -> {
            n.estado.cambiar(false) { it.hijo("relevos")[p["equipo"].take(20)] = obj("nombre" to p["nombre"].take(40), "tipo" to p["tipo"].take(12), "visto" to System.currentTimeMillis(), "alDia" to (p["aldia"].toLongOrNull() ?: 0)) }
            Respuesta.json(obj("rev" to n.estado.rev, "epoca" to n.epoca, "listo" to !n.restaurando, "firma" to n.firmaNube(), "linaje" to n.estado.leer { it["linaje"] }, "pasarA" to n.estado.leer { it["pasarA"] }))
        }
        "estado" -> Respuesta.datos(n.estado.texto().toByteArray(), "application/json; charset=utf-8").con("Cache-Control", "no-store")
        "lista" -> Respuesta.json(obj("hay" to n.listaNube()))
        "ceder" -> { n.congelado = if (p.json.si("no")) 0 else System.currentTimeMillis() + 600_000
            if (n.congelado > 0) { val fin = System.currentTimeMillis() + 5000; while (n.tareas.activas > 0 && System.currentTimeMillis() < fin) Thread.sleep(100); if (n.tareas.activas > 0) { n.congelado = 0; throw Falla(409, "Hay tareas en curso en el dispositivo principal. Espera a que terminen") } }
            n.indice.tocar("nube", "/"); Respuesta.ok() }
        "entregar" -> { val j = p.json; if (j.num("epoca") <= n.epoca) throw Falla(409, "La mudanza no cuadra")
            val f = n.estado.leer { it.txt("fichaRelevo") }; val id = n.idNube; val h = n.huella; val url = "https://${p.ip.hostAddress}:${j.num("puerto")}"
            Thread { Thread.sleep(400); n.serRelevo(f, id, h, listOf(url)) }.start(); Respuesta.ok() }
        else -> throw Falla(404, "No existe")
    }

    // ---- Lo que solo se hace en el propio dispositivo ----

    private fun local(p: Pedido, r: String): Respuesta {
        val j = if (p.metodo == "GET") obj() else p.json
        when (r) {
            "situacion" -> { if (n.modo == "nada") n.discos.refrescar(); return Respuesta.json(obj("modo" to n.modo, "equipo" to n.nombreEquipo, "tipo" to n.plataforma.tipoEquipo, "relevo" to if (n.modo == "relevo") n.relevo.json() else null,
                "vinculo" to n.equipo.leer { e -> obj("nombre" to e.hijo("vinculo")["nombre"]) }, "traen" to n.discos.sueltos.filter { it.nube != null }.map { obj("huella" to it.f.huella, "disco" to it.f.nombre, "nombre" to it.nube!!["nombre"], "equipo" to it.nube["equipo"], "fecha" to it.nube["fecha"]) })) }
            "crear" -> n.crear(j.txt("nombre"), j.txt("clave"))
            "retomar" -> { frenar("disco"); try { n.retomar(j.txt("huella"), j.txt("clave")) } catch (e: Falla) { if (e.codigo == 401) fallo("disco"); throw e } }
            "buscar" -> { var l = Red.buscar(1500).filter { it.txt("equipoId") != n.equipoId }
                if (l.isEmpty()) l = Red.barrer(n.puertoSeguro).mapNotNull { ip -> try { Remoto("https://$ip:${n.puertoSeguro}", null).pedir("GET", "/api/hola", espera = 4000).also { it["host"] = ip } } catch (_: Exception) { null } }.filter { it.txt("equipoId") != n.equipoId }
                return Respuesta.json(obj("hay" to l.map { obj("nombre" to it["nombre"], "equipo" to it["equipo"], "tipo" to it["tipo"], "url" to "https://${it.txt("host")}:${it.num("puerto")}") })) }
            "conectar" -> { // como cliente o como relevo
                if (n.modo == "principal") throw Falla(409, "Este dispositivo ya es una nube")
                var u = j.txt("url").trim().trimEnd('/'); if (!u.contains("://")) u = "https://$u"; u = u.replace("http://", "https://").replace(":${n.puertoClaro}", ":${n.puertoSeguro}")
                if (!Regex("https://[^/:]+(:\\d+)?").matches(u)) throw Falla(400, "Esa dirección no se entiende"); if (!Regex(":\\d+$").containsMatchIn(u)) u += ":${n.puertoSeguro}"
                val rel = j.si("relevo"); val x = Remoto(u, null)
                val e = try { x.pedir("POST", "/api/entrar", obj("clave" to j.txt("clave"), "codigo" to j.txt("codigo"), "nombre" to n.nombreEquipo, "app" to true, "relevo" to rel)) } catch (e: java.io.IOException) { throw Falla(404, "No contesta nadie en esa dirección. Revisa que estén en la misma red") }
                val h = x.vista ?: throw Falla(500, "No se pudo verificar la nube")
                if (rel) n.serRelevo(e.txt("ficha"), e.txt("id"), h, listOf(u)) else n.serCliente(obj("id" to e["id"], "nombre" to e["nombre"], "huella" to h, "ficha" to e["ficha"], "urls" to lista(listOf(u)))) }
            "ir" -> { val v = n.equipo.leer { LinkedHashMap(it.hijo("vinculo")) }; if (v.txt("id").isEmpty()) throw Falla(409, "Este dispositivo no está conectado a ninguna nube")
                val (x, h) = n.localizar(v.txt("id"), v.txt("huella"), v.txt("ficha"), (v["urls"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()) ?: throw Falla(404, "No encuentro tu nube. Revisa que esté encendida y en la misma red")
                n.equipo.cambiar { e -> e.hijo("vinculo").let { it["nombre"] = h["nombre"]; it["urls"] = lista(listOf(x.url) + ((v["urls"] as? List<*>) ?: emptyList<Any>()).filter { u -> u != x.url }.take(5)) } }
                return Respuesta.json(obj("url" to x.url, "huella" to v["huella"], "ficha" to if (n.modo == "cliente") v["ficha"] else "", "equipo" to h["equipo"])) }
            "mando" -> { val f = j.si("forzar"); n.relevo.tomarMando(f) }
            "desconectar" -> n.soltarNube()
            "salir" -> { if (n.modo == "principal" && !n.claveBuena(j.txt("clave"))) throw Falla(401, "La contraseña no es correcta"); n.soltarNube() }
            else -> throw Falla(404, "No existe")
        }
        return Respuesta.ok()
    }

    companion object { const val VERSION = "0.2.0" }
}
