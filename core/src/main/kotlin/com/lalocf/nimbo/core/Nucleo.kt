package com.lalocf.nimbo.core

import java.io.File
import java.text.Normalizer
import java.util.concurrent.*

/** Une todo. Un dispositivo puede ser: nada (recién instalado), principal, relevo o cliente. */
class Nucleo(val plataforma: Plataforma, val puertoSeguro: Int = 4849, val puertoClaro: Int = 4848, val puertoPropio: Int = 4850) {
    /** Lo de este aparato: no viaja. */
    val equipo = Estado(File(plataforma.datos, "equipo.json"))
    /** La nube: viaja completa. */
    val estado = Estado(File(plataforma.datos, "nube.json"))
    val equipoId: String
    val nombreEquipo get() = equipo.leer { it.txt("nombre") }.ifEmpty { plataforma.nombreEquipo }
    @Volatile var modo = "nada"; private set
    @Volatile var atrasado: Obj? = null
    @Volatile var congelado = 0L
    @Volatile var restaurando = false
    /** Solo la interfaz de este aparato conoce esta ficha. */
    val fichaLocal = Cripto.ficha()
    val inicio = System.currentTimeMillis()

    val llavero = Llavero(this)
    val discos = Discos(this)
    val tareas = Tareas(this)
    val indice = Indice(this)
    val archivos = Archivos(this)
    val relevo = Relevo(this)
    val copias = Copias(this)
    val boveda = Boveda(this)
    val rutas = Rutas(this)
    private var publico: ServidorHttp? = null
    private var propio: ServidorHttp? = null
    private var red: Red? = null
    private val reloj = Executors.newScheduledThreadPool(2) { r -> Thread(r, "nimbo-reloj").apply { isDaemon = true } }
    @Volatile private var porGuardar: ScheduledFuture<*>? = null

    val idNube get() = estado.leer { it.txt("id") }
    val epoca get() = estado.leer { it.num("epoca") }
    @Volatile var huella = ""; private set
    val nombreLocal get() = red?.nombreLocal ?: ""

    init {
        plataforma.datos.mkdirs(); plataforma.cache.mkdirs()
        if (equipo.leer { it.txt("id") }.isEmpty()) equipo.cambiar { it["id"] = Cripto.hex(Cripto.bytes(6)) }
        equipoId = equipo.leer { it.txt("id") }
        val g = { if (porGuardar?.isDone != false) try { porGuardar = reloj.schedule({ guardarYa() }, 800, TimeUnit.MILLISECONDS) } catch (_: RejectedExecutionException) {} }
        equipo.alCambiar = g; estado.alCambiar = g
    }

    /** Se conectó o se quitó algo: no hay que esperar a la siguiente revisión. */
    fun discosCambiaron() = seguro { if (discos.refrescar() && modo == "principal") { indice.revisar(); llavero.guardarEnDiscos() } }

    fun registro(t: String) = plataforma.registro(t)

    fun guardarYa() {
        try { if (equipo.sucio) equipo.guardar(); if (estado.sucio && modo != "nada" && modo != "cliente") estado.guardar(); llavero.guardarEnDiscos() }
        catch (e: Exception) { registro("Guardar: $e") }
    }

    fun iniciar() {
        val m = equipo.leer { it.txt("modo", "nada") }
        propio = ServidorHttp(rutas::atender, 24, ::registro).also { it.abrir(puertoPropio, null, true) }
        when (m) { "principal" -> encender(); "relevo" -> { modo = "relevo"; relevo.abrir() }; "cliente" -> modo = "cliente" }
        plataforma.alCambiarModo(modo)
        // Android avisa al conectar un disco, así que ahí solo se revisa de vez en cuando para no gastar batería.
        val cada = if (plataforma.tipoEquipo == "compu") 8L else 40L
        reloj.scheduleWithFixedDelay({ seguro { if (modo == "principal" && discos.refrescar()) { indice.revisar(); llavero.guardarEnDiscos() } else if (modo == "nada") discos.refrescar() } }, 3, cada, TimeUnit.SECONDS)
        reloj.scheduleWithFixedDelay({ seguro { if (modo == "principal") { vigilar(); copias.revisar() } } }, 5, 60, TimeUnit.SECONDS)
        reloj.scheduleWithFixedDelay({ seguro { if (modo == "principal") { archivos.purgar(estado.leer { it.hijo("ajustes").num("papelera", 30) }); indice.revisar(true) } } }, 6, 6, TimeUnit.HOURS)
    }
    private fun seguro(b: () -> Unit) = try { b() } catch (e: Throwable) { registro("Reloj: $e") }

    fun detener() { guardarYa(); publico?.cerrarTodo(); propio?.cerrarTodo(); red?.cerrar(); relevo.cerrar(); tareas.parar(); indice.parar(); reloj.shutdownNow() }

    // ---- Papeles ----

    fun crear(nombre: String, clave: String) {
        if (modo != "nada") throw Falla(409, "Este dispositivo ya tiene una nube")
        exigirClave(clave); val nom = nombre.trim().ifEmpty { "Mi nube" }.take(40)
        val id = Cripto.nuevaIdentidad("Nimbo", listOf("nimbo.local", "localhost"))
        estado.poner(obj("id" to Cripto.hex(Cripto.bytes(12)), "nombre" to nom, "epoca" to 1, "rev" to 1, "creada" to System.currentTimeMillis(),
            "cert" to Cripto.b64(id.cert), "llave" to Cripto.b64(id.llave), "fichaRelevo" to Cripto.ficha(), "linaje" to Cripto.ficha(8),
            "ajustes" to obj("papelera" to 30, "http" to false, "aprobar" to false), "sesiones" to lista()))
        ponerClave(clave); equipo.cambiar { it["linaje"] = estado.leer { e -> e.txt("linaje") } }
        serPrincipal { }
        anotar("nube", "Creaste tu nube en $nombreEquipo")
    }

    fun exigirClave(c: String) { if (c.length < 8) throw Falla(400, "La contraseña necesita al menos 8 caracteres") }

    fun ponerClave(c: String) {
        val s1 = Cripto.bytes(16); val s2 = Cripto.bytes(16)
        val h = Cripto.derivar(c, s1, Cripto.VUELTAS); val l = Cripto.derivar(c, s2, Cripto.VUELTAS)
        estado.cambiar {
            it["clave"] = obj("sal" to Cripto.b64(s1), "vueltas" to Cripto.VUELTAS, "hash" to Cripto.b64(h))
            it["sobre"] = obj("sal" to Cripto.b64(s2), "vueltas" to Cripto.VUELTAS, "llave" to Cripto.b64(l))
        }
    }

    fun claveBuena(c: String): Boolean {
        val k = estado.leer { LinkedHashMap(it.hijo("clave")) }; if (k.txt("hash").isEmpty()) return false
        return Cripto.igual(Cripto.b64(Cripto.derivar(c, Cripto.de64(k.txt("sal")), k.num("vueltas").toInt())), k.txt("hash"))
    }

    fun serPrincipal(cambio: (Obj) -> Unit) {
        estado.cambiar { cambio(it); it.hijo("relevos").remove(equipoId) }; estado.guardar()
        equipo.cambiar { it["modo"] = "principal"; it.remove("vinculo"); it.remove("firmaNube"); it["linaje"] = estado.leer { e -> e.txt("linaje") } }; equipo.guardar()
        atrasado = null; congelado = 0
        relevo.cerrar(); encender(); plataforma.alCambiarModo(modo)
    }

    private fun encender() {
        apagarPublico()
        val id = estado.leer { Cripto.Identidad(Cripto.de64(it.txt("cert")), Cripto.de64(it.txt("llave"))) }
        huella = id.huella; modo = "principal"
        llavero.olvidarEscritos(); discos.refrescar(); indice.revisar()
        val s = ServidorHttp(rutas::atender, if (plataforma.gamaBaja) 32 else 80, ::registro, plataforma::asomar, rutas::avisoCertificado); val tls = Cripto.contextoServidor(id)
        rutas.avisoPuertos = ""
        try { s.abrir(puertoSeguro, tls); s.abrir(puertoClaro, tls) }
        catch (e: java.io.IOException) { registro("Puertos ocupados: $e"); rutas.avisoPuertos = "Otra app está usando los puertos $puertoClaro o $puertoSeguro" }
        publico = s; red = Red(this).also { it.abrir() }
        try { reloj.execute { seguro { llavero.guardarEnDiscos() } } } catch (_: RejectedExecutionException) {}
    }
    private fun apagarPublico() { publico?.cerrarTodo(); publico = null; red?.cerrar(); red = null }

    /** Deja de ser el principal: ahora sigue a otro dispositivo. */
    fun serRelevo(ficha: String, idNube: String, huellaNube: String, urls: List<String>) {
        estado.guardar(); modo = "relevo"
        equipo.cambiar { it["modo"] = "relevo"; it["vinculo"] = obj("id" to idNube, "huella" to huellaNube, "ficha" to ficha, "urls" to lista(urls)); it["firmaNube"] = "" }; equipo.guardar()
        apagarPublico(); discos.refrescar(); indice.revisar(); congelado = 0; atrasado = null
        relevo.cerrar(); relevo.abrir(); plataforma.alCambiarModo(modo)
    }

    fun serCliente(v: Obj) { modo = "cliente"; equipo.cambiar { it["modo"] = "cliente"; it["vinculo"] = v }; equipo.guardar(); plataforma.alCambiarModo(modo) }

    /** Empezar de cero en este aparato. Los archivos no se tocan. */
    fun soltarNube() {
        guardarYa(); relevo.cerrar(); apagarPublico(); modo = "nada"
        equipo.cambiar { it["modo"] = "nada"; it.remove("vinculo"); it.remove("firmaNube"); it.remove("alDia") }; equipo.guardar()
        estado.poner(obj()); File(estado.archivo.path + ".antes").delete(); discos.refrescar(); indice.revisar(); plataforma.alCambiarModo(modo)
    }

    /** La nube viene en un disco: con la contraseña, este aparato sigue donde se quedó el otro. */
    fun retomar(huellaDisco: String, clave: String) {
        if (modo == "relevo" || modo == "cliente") throw Falla(409, "Primero desconecta este dispositivo de la nube actual")
        discos.refrescar()
        val s = discos.sueltos.find { it.f.huella == huellaDisco }; val raiz = s?.f?.raiz ?: discos.todos().find { it.huella == huellaDisco }?.raiz ?: throw Falla(404, "Ese disco ya no está conectado")
        val paq = Llavero.leerCabecera(raiz) ?: throw Falla(404, "Ese disco no trae una nube")
        if (modo == "principal" && paq.txt("id") != idNube) throw Falla(409, "Ese disco trae otra nube distinta")
        val e = Llavero.abrir(paq, clave)
        val copia = File(raiz, "$OCULTA/minube"); val trae = File(raiz, "$OCULTA/minube.lista").isFile && copia.isDirectory
        val mismo = equipo.leer { it.txt("linaje") } == e.txt("linaje")
        if (modo == "principal") apagarPublico()
        // Si aquí no están los archivos de "Mi nube", empieza otro linaje: así el aparato anterior los aporta en vez de perderlos.
        if (!trae && !mismo) e["linaje"] = Cripto.ficha(8)
        restaurando = trae
        estado.poner(e); serPrincipal { it["epoca"] = maxOf(it.num("epoca"), paq.num("epoca")) + 1 }
        anotar("mudanza", "Tu nube ahora vive en $nombreEquipo")
        if (trae) tareas.lanzar("Traer Mi nube desde ${s?.f?.nombre ?: "el disco"}", "nube") { t ->
            try { t.total = copia.walk().filter { it.isFile }.sumOf { it.length() }
                archivos.espejo(copia, plataforma.miNube, File(plataforma.miNube, "$OCULTA/retirados/${System.currentTimeMillis()}"), t) } finally { restaurando = false; indice.tocar("nube", "/") }
            null
        }
    }

    /** ¿Otro dispositivo ya tomó el mando de esta misma nube? Entonces este pasa a ser su relevo. */
    private fun vigilar() {
        val yo = idNube
        for (o in Red.buscar(900)) if (o.txt("id") == yo && o.txt("equipoId") != equipoId && o.num("epoca") > epoca) {
            val url = "https://${o.txt("host")}:${o.num("puerto")}"; val f = estado.leer { it.txt("fichaRelevo") }
            // No basta con que lo diga: tiene que demostrar que tiene la llave de la nube.
            val h = try { Remoto(url, huella, f).pedir("GET", "/api/hola") } catch (e: Exception) { continue }
            if (h.txt("id") == yo && h.num("epoca") > epoca) { registro("El mando ahora lo tiene ${h.txt("equipo")}"); serRelevo(f, yo, huella, listOf(url)); return }
        }
    }

    /** Encuentra una nube por su identidad, aunque haya cambiado de dispositivo o de dirección. */
    fun localizar(id: String, huellaNube: String, ficha: String, urls: List<String>): Pair<Remoto, Obj>? {
        fun prueba(u: String): Pair<Remoto, Obj>? = try { val r = Remoto(u, huellaNube, ficha); val h = r.pedir("GET", "/api/hola", espera = 6000); if (h.txt("id") == id && h.txt("equipoId") != equipoId) r to h else null } catch (_: Exception) { null }
        val hallados = Red.buscar(700).filter { it.txt("id") == id && it.txt("equipoId") != equipoId }.sortedByDescending { it.num("epoca") }
        for (o in hallados) prueba("https://${o.txt("host")}:${o.num("puerto")}")?.let { return it }
        for (u in urls) prueba(u)?.let { return it }
        for (ip in Red.barrer(puertoSeguro)) prueba("https://$ip:$puertoSeguro")?.let { return it }
        return null
    }

    /** Con poca batería o mucho calor, lo que puede esperar, espera. */
    fun cansado(): Boolean {
        if (!estado.leer { it.hijo("ajustes").si("cuidar", true) }) return false
        val s = plataforma.salud(); val b = s["bateria"] as? Number; val t = s["temperatura"] as? Number
        return (b != null && b.toInt() < 15 && s["cargando"] != true) || (t != null && t.toDouble() >= 44)
    }

    fun hola() = obj("nimbo" to 1, "id" to idNube, "nombre" to estado.leer { it["nombre"] }, "epoca" to epoca, "equipo" to nombreEquipo, "equipoId" to equipoId,
        "tipo" to plataforma.tipoEquipo, "puerto" to puertoSeguro, "claro" to puertoClaro, "huella" to huella)

    fun exigirEscritura() { if (congelado > System.currentTimeMillis()) throw Falla(503, "Tu nube se está mudando a otro dispositivo. Espera un momento", "mudanza") }

    fun anfitrion(): String = Normalizer.normalize(estado.leer { it.hijo("ajustes").txt("anfitrion", "nimbo") }.lowercase(), Normalizer.Form.NFD).replace(Regex("[^a-z0-9-]"), "").ifEmpty { "nimbo" }.take(40)

    fun anotar(tipo: String, t: String) = estado.cambiar(false) { e -> val a = e.hijos("actividad"); a.add(0, obj("tipo" to tipo, "t" to t, "f" to System.currentTimeMillis())); while (a.size > 200) a.removeAt(a.size - 1) }

    @Volatile private var firmaMemo = Triple(-1L, 0L, "")
    /** Resumen de lo que hay en Mi nube: si cambia, los relevos saben que toca sincronizar. */
    fun firmaNube(): String {
        val m = firmaMemo; val ver = indice.version; val ya = System.currentTimeMillis()
        if (m.first == ver && ya - m.second < 120_000) return m.third
        return calcularFirma().also { firmaMemo = Triple(ver, ya, it) }
    }
    private fun calcularFirma(): String { val v = discos.buscar("nube") ?: return ""; val s = java.security.MessageDigest.getInstance("SHA-256")
        listaNube(v).sortedBy { it.txt("p") }.forEach { s.update("${it["p"]}|${it["t"]}|${it["m"]}\n".toByteArray()) }; return Cripto.hex(s.digest()).take(24) }

    fun listaNube(v: Volumen = discos.pedir("nube")): List<Obj> {
        val b = v.raiz; val out = ArrayList<Obj>()
        b.walkTopDown().onEnter { it.name != OCULTA }.forEach { f -> if (f != b && f.name != OCULTA && !f.name.endsWith(".nimbotmp")) out.add(obj("p" to v.relativa(f), "d" to f.isDirectory, "t" to if (f.isDirectory) 0 else f.length(), "m" to if (f.isDirectory) 0 else f.lastModified())) }
        return out
    }
}

/** Copias automáticas de una carpeta a otro disco, y "Mi nube" dentro de los discos que la llevan. */
class Copias(private val n: Nucleo) {
    private val corriendo = ConcurrentHashMap.newKeySet<String>()
    private val hechas = ConcurrentHashMap<String, String>()

    fun revisar() {
        if (n.congelado > System.currentTimeMillis() || n.restaurando || n.cansado()) return
        val ya = System.currentTimeMillis()
        for (c in n.estado.leer { it.hijos("copias").map { c -> LinkedHashMap(c) } }) {
            val cada = when (c.txt("cada")) { "hora" -> 3_600_000L; "dia" -> 86_400_000L; "semana" -> 604_800_000L; else -> continue }
            if (ya - c.num("ultima") >= cada && n.discos.buscar(c.txt("v1")) != null && n.discos.buscar(c.txt("v2")) != null) correr(c.txt("id"))
        }
        llevarNube()
    }

    fun correr(id: String): Tarea? {
        val c = n.estado.leer { e -> e.hijos("copias").find { it.txt("id") == id }?.let { LinkedHashMap(it) } } ?: throw Falla(404, "Esa copia ya no existe")
        val a = n.discos.pedir(c.txt("v1")); val b = n.discos.pedir(c.txt("v2")); if (b.soloLectura) throw Falla(403, "${b.nombre} es de solo lectura")
        val de = a.ruta(c.txt("p1")); val al = b.ruta(c.txt("p2"))
        if (!corriendo.add(id)) return null
        return n.tareas.lanzar("Copia de ${de.name.ifEmpty { a.nombre }} a ${b.nombre}", a.id, b.id) { t ->
            try {
                val k = n.archivos.espejo(de, al, File(b.oculta, "retirados/$id/${System.currentTimeMillis()}"), t)
                File(b.oculta, "retirados/$id").listFiles()?.forEach { if ((it.name.toLongOrNull() ?: 0) < System.currentTimeMillis() - 30L * 86_400_000) it.deleteRecursively() }
                n.estado.cambiar { e -> e.hijos("copias").find { it.txt("id") == id }?.let { it["ultima"] = System.currentTimeMillis(); it["cambios"] = k; it.remove("error") } }
                n.indice.tocar(b.id, b.relativa(al)); null
            } catch (e: Exception) { if (e !is Cancelada) n.estado.cambiar { s -> s.hijos("copias").find { it.txt("id") == id }?.let { it["ultima"] = System.currentTimeMillis(); it["error"] = e.message } }; throw e }
            finally { corriendo.remove(id) }
        }
    }

    private fun llevarNube() {
        val quieren = n.estado.leer { e -> e.hijo("discos").filter { (it.value as? Map<*, *>)?.get("llevaNube") == true }.keys.toList() }
        if (quieren.isEmpty()) return
        val firma = n.firmaNube()
        for (id in quieren) {
            val v = n.discos.buscar(id) ?: continue; if (v.soloLectura) continue
            val ok = File(v.oculta, "minube.lista")
            if (hechas[id] == firma || (try { ok.readText() } catch (_: Exception) { "" }) == firma || !corriendo.add("nube$id")) continue
            n.tareas.lanzar("Guardar Mi nube en ${v.nombre}", "nube", id) { t ->
                try { t.total = n.plataforma.miNube.walk().filter { it.isFile }.sumOf { it.length() }
                    n.archivos.espejo(n.plataforma.miNube, File(v.oculta, "minube"), null, t); ok.writeText(firma); hechas[id] = firma; null } finally { corriendo.remove("nube$id") }
            }
        }
    }
}
