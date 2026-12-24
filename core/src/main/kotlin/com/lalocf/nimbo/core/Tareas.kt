package com.lalocf.nimbo.core

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class Tarea(val id: String, val titulo: String, val vols: Set<String>) {
    @Volatile var total = 0L
    @Volatile var hecho = 0L
    @Volatile var detalle = ""
    @Volatile var estado = "espera"
    @Volatile var resultado: Any? = null
    @Volatile var cancelada = false
    @Volatile var fin = 0L
    fun seguir() { if (cancelada) throw Cancelada() }
    fun json() = obj("id" to id, "titulo" to titulo, "total" to total, "hecho" to hecho, "detalle" to detalle, "estado" to estado, "resultado" to resultado)
}
class Cancelada : Exception("Cancelada")

/** Trabajos largos (copiar, comprimir, buscar repetidos…): siguen aunque cierres el navegador. */
class Tareas(private val n: Nucleo) {
    private val todas = ConcurrentHashMap<String, Tarea>()
    private val grupo = Executors.newFixedThreadPool(if (n.plataforma.gamaBaja) 1 else 2) { r -> Thread(r, "nimbo-tarea").apply { isDaemon = true; priority = 4 } }

    fun lanzar(titulo: String, vararg vols: String, b: (Tarea) -> Any?): Tarea {
        val t = Tarea(Cripto.ficha(6), titulo, vols.toSet()); todas[t.id] = t
        grupo.execute {
            try { t.seguir(); t.estado = "corre"; t.resultado = b(t); t.estado = "lista" }
            catch (e: Cancelada) { t.estado = "cancelada" }
            catch (e: Falla) { t.estado = "error"; t.detalle = e.message ?: "" }
            catch (e: Throwable) { t.estado = "error"; t.detalle = if ((e.message ?: "").contains("space", true)) "Ya no hay espacio" else "Falló: ${e.message ?: e.javaClass.simpleName}"; n.registro("${t.titulo}: $e") }
            t.fin = System.currentTimeMillis()
        }
        return t
    }
    fun ver(id: String) = todas[id]
    fun usa(vol: String) = todas.values.any { it.fin == 0L && vol in it.vols }
    val activas get() = todas.values.count { it.fin == 0L }
    fun json(): List<Obj> {
        val ya = System.currentTimeMillis()
        todas.values.removeAll { it.fin > 0 && ya - it.fin > (if (it.resultado is Collection<*>) 600_000 else 60_000) }
        return todas.values.sortedBy { it.id }.map { t -> t.json().also { if (t.resultado is Collection<*>) it["resultado"] = true } }
    }
    fun parar() { todas.values.forEach { it.cancelada = true }; grupo.shutdown() }
}
