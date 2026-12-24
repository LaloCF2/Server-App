package com.lalocf.nimbo.core

import java.io.File
import java.io.FileOutputStream

/** Un mapa JSON en disco, con candado y guardado a prueba de apagones. */
class Estado(val archivo: File) {
    private var d: Obj = cargar()
    @Volatile var sucio = false; private set
    @Volatile var alCambiar: () -> Unit = {}

    private fun cargar(): Obj {
        for (f in listOf(archivo, File(archivo.path + ".antes"))) try { if (f.isFile) return Json.leerObj(f.readText()) } catch (_: Exception) {}
        return obj()
    }

    fun <T> leer(b: (Obj) -> T): T = synchronized(this) { b(d) }

    /** Con [viaja] en falso el cambio se guarda aquí, pero no se avisa a los relevos (por ejemplo, "visto hace…"). */
    fun <T> cambiar(viaja: Boolean = true, b: (Obj) -> T): T {
        val r = synchronized(this) { val r = b(d); if (viaja) d["rev"] = d.num("rev") + 1; sucio = true; r }
        alCambiar(); return r
    }

    fun poner(nuevo: Obj) { synchronized(this) { d = nuevo; sucio = true }; guardar() }
    fun texto(): String = synchronized(this) { Json.escribir(d) }
    val rev: Long get() = leer { it.num("rev") }

    fun guardar() {
        val t = synchronized(this) { sucio = false; Json.escribir(d) }
        escribirSeguro(archivo, t.toByteArray(), true)
    }

    companion object {
        private val candados = Array(8) { Any() }
        fun escribirSeguro(f: File, b: ByteArray, antes: Boolean = false) = synchronized(candados[(f.path.hashCode() and 7)]) {
            f.parentFile?.mkdirs()
            val t = File(f.path + ".tmp")
            FileOutputStream(t).use { it.write(b); try { it.fd.sync() } catch (_: java.io.IOException) {} }
            if (antes && f.exists()) { val v = File(f.path + ".antes"); v.delete(); f.renameTo(v) }
            if (!t.renameTo(f)) { f.delete(); if (!t.renameTo(f)) throw java.io.IOException("No se pudo guardar ${f.name}") }
        }
    }
}
