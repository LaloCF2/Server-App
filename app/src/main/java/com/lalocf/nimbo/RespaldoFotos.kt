package com.lalocf.nimbo

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.MediaStore
import com.lalocf.nimbo.core.txt
import com.lalocf.nimbo.core.hijo
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Manda a la nube las fotos y videos nuevos de la cámara. Solo en teléfonos que entran como cliente. */
class RespaldoFotos : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Thread { val falta = try { correr(applicationContext) } catch (e: Exception) { anota(applicationContext, "No se pudo: ${e.message}"); true }; jobFinished(p, falta) }.start(); return true
    }
    override fun onStopJob(p: JobParameters): Boolean { parar.set(true); return true }

    companion object {
        private val corriendo = AtomicBoolean(); private val parar = AtomicBoolean()
        fun anota(c: Context, t: String) = c.gustos.edit().putString("fotosDetalle", t).apply()

        fun programar(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java); js.cancel(7); js.cancel(8)
            if (!c.gustos.getBoolean("fotos", false)) return
            val red = if (c.gustos.getBoolean("fotosWifi", true)) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY; val n = ComponentName(c, RespaldoFotos::class.java)
            js.schedule(JobInfo.Builder(7, n).setRequiredNetworkType(red).setPersisted(true).setPeriodic(30 * 60_000L).build())
            js.schedule(JobInfo.Builder(8, n).setRequiredNetworkType(red).build())
        }

        /** Devuelve true si quedó algo pendiente. */
        fun correr(c: Context): Boolean {
            val g = c.gustos; val n = c.nimbo.nucleo
            if (!g.getBoolean("fotos", false) || n.modo != "cliente" || !Permisos.fotos(c) || !corriendo.compareAndSet(false, true)) return false
            parar.set(false)
            try {
                val v = n.equipo.leer { LinkedHashMap(it.hijo("vinculo")) }
                val r = n.localizar(v.txt("id"), v.txt("huella"), v.txt("ficha"), (v["urls"] as? List<*>)?.filterIsInstance<String>() ?: emptyList())?.first ?: run { anota(c, "Esperando a encontrar tu nube"); return true }
                val col = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA); val u = MediaStore.Files.getContentUri("external")
                val base = "(${MediaStore.Files.FileColumns.MEDIA_TYPE}=1 OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=3) AND ${MediaStore.MediaColumns.DATA} LIKE '%/DCIM/%'"
                val l = ArrayList<Pair<Long, String>>(); var ult = g.getLong("fotosUltima", 0)
                c.contentResolver.query(u, arrayOf(MediaStore.MediaColumns._ID), base, null, "${MediaStore.MediaColumns._ID} DESC")?.use { if (it.moveToFirst() && it.getLong(0) < ult) ult = 0 }
                c.contentResolver.query(u, col, "$base AND ${MediaStore.MediaColumns._ID} > ?", arrayOf(ult.toString()), "${MediaStore.MediaColumns._ID} ASC")?.use { while (it.moveToNext()) l.add(it.getLong(0) to (it.getString(1) ?: "")) }
                var k = 0
                for ((id, ruta) in l) {
                    if (parar.get()) return true
                    val f = File(ruta)
                    if (f.isFile && f.length() > 0 && !f.name.startsWith(".")) { anota(c, "Respaldando ${k + 1} de ${l.size}"); r.subirArchivo(f, "nube", "/Fotos/${n.nombreEquipo.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()}", f.name, "saltar") }
                    k++; g.edit().putLong("fotosUltima", id).apply()
                }
                anota(c, "Todo respaldado"); return false
            } finally { corriendo.set(false) }
        }
    }
}
