package com.lalocf.nimbo

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.util.Log
import com.lalocf.nimbo.core.DiscoFisico
import com.lalocf.nimbo.core.Obj
import com.lalocf.nimbo.core.Plataforma
import com.lalocf.nimbo.core.obj
import java.io.ByteArrayOutputStream
import java.io.File

/** Lo que el motor necesita saber de un aparato Android. */
class Telefono(private val c: Context) : Plataforma {
    private val am = c.getSystemService(ActivityManager::class.java)
    private val memoria get() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }

    override val datos = File(c.filesDir, "nube")
    override val cache = File(c.cacheDir, "nimbo")
    override val miNube: File get() = if (Permisos.archivos(c)) File(Environment.getExternalStorageDirectory(), "Nimbo") else File(c.getExternalFilesDir(null) ?: c.filesDir, "Nimbo")
    override val interno: File? get() = if (Permisos.archivos(c)) Environment.getExternalStorageDirectory() else null
    override val nombreEquipo: String = (Settings.Global.getString(c.contentResolver, "device_name") ?: "").ifBlank { Build.MODEL }
    override val tipoEquipo: String = when {
        c.getSystemService(UiModeManager::class.java).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION -> "tele"
        c.resources.configuration.smallestScreenWidthDp >= 600 -> "tablet"
        else -> "telefono"
    }
    override val gamaBaja = am.isLowRamDevice || memoria.totalMem < 3_300_000_000L

    override fun discos(): List<DiscoFisico> {
        val sm = c.getSystemService(StorageManager::class.java); val l = ArrayList<DiscoFisico>()
        for (v in sm.storageVolumes) {
            if (v.isPrimary || (v.state != Environment.MEDIA_MOUNTED && v.state != Environment.MEDIA_MOUNTED_READ_ONLY)) continue
            val uuid = v.uuid ?: continue; val raiz = raizDe(v, uuid) ?: continue
            val nombre = v.getDescription(c) ?: "Disco"
            val sd = nombre.contains("SD", true) || nombre.contains("tarjeta", true)
            val lee = v.state == Environment.MEDIA_MOUNTED_READ_ONLY || !seEscribe(raiz)
            l.add(DiscoFisico(raiz, nombre, if (sd) "sd" else if (raiz.totalSpace > 140_000_000_000L) "disco" else "usb", uuid, lee))
        }
        return l
    }

    /** Las memorias USB no salen en /storage: con el permiso de todos los archivos se leen en /mnt/media_rw. */
    private fun raizDe(v: StorageVolume, uuid: String): File? {
        val p = ArrayList<File>(); if (Build.VERSION.SDK_INT >= 30) v.directory?.let(p::add)
        p.add(File("/storage/$uuid")); p.add(File("/mnt/media_rw/$uuid"))
        return p.firstOrNull { it.isDirectory && it.canRead() && it.list() != null }
    }
    private val probados = HashMap<String, Boolean>()
    private fun seEscribe(r: File): Boolean = synchronized(probados) {
        probados[r.path]?.let { if (it) return true }
        val t = File(r, ".nimbo-prueba")
        (try { t.createNewFile() || t.exists() } catch (e: Exception) { false }).also { t.delete(); probados[r.path] = it }
    }

    override fun miniatura(f: File, tipo: String, lado: Int): ByteArray? {
        val b: Bitmap = when {
            tipo == "foto" -> foto(f, lado)
            tipo == "video" -> MediaMetadataRetriever().let { m -> try { m.setDataSource(f.path); if (Build.VERSION.SDK_INT >= 27) m.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, lado * 2, lado * 2) else m.getFrameAtTime(1_000_000) } finally { m.release() } }
            tipo == "musica" -> MediaMetadataRetriever().let { m -> try { m.setDataSource(f.path); m.embeddedPicture?.let { decodificar(it, lado) } } finally { m.release() } }
            tipo == "app" && f.name.endsWith(".apk", true) -> c.packageManager.getPackageArchiveInfo(f.path, 0)?.applicationInfo?.let { i -> i.sourceDir = f.path; i.publicSourceDir = f.path
                val d = i.loadIcon(c.packageManager); Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, 192, 192); d.draw(Canvas(it)) } }
            f.name.endsWith(".pdf", true) -> ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { p -> PdfRenderer(p).use { r -> r.openPage(0).use { g -> val w = lado; Bitmap.createBitmap(w, (w.toLong() * g.height / g.width).toInt().coerceIn(1, w * 3), Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE); g.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } } }
            else -> null
        } ?: return null
        val k = lado.toFloat() / minOf(b.width, b.height); val s = if (k < .95f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
        val o = ByteArrayOutputStream(); s.compress(if (tipo == "app") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 80, o); return o.toByteArray()
    }

    private fun foto(f: File, lado: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val m = minOf(i.size.width, i.size.height); if (m > lado) d.setTargetSampleSize((m / lado).coerceAtLeast(1)) }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inSampleSize = Integer.highestOneBit((minOf(o.outWidth, o.outHeight) / lado).coerceAtLeast(1)); o.inJustDecodeBounds = false
        val b = BitmapFactory.decodeFile(f.path, o) ?: return null
        val g = when (try { ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } catch (e: Exception) { 1 }) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> return b }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(g) }, true)
    }
    private fun decodificar(d: ByteArray, lado: Int): Bitmap? { val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(d, 0, d.size, o)
        o.inSampleSize = Integer.highestOneBit((minOf(o.outWidth, o.outHeight) / lado).coerceAtLeast(1)); o.inJustDecodeBounds = false; return BitmapFactory.decodeByteArray(d, 0, d.size, o) }

    override fun salud(): Obj {
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); val m = memoria; val r = Runtime.getRuntime()
        return obj("bateria" to b?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) },
            "cargando" to ((b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0), "temperatura" to b?.let { it.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0 },
            "ramTotal" to m.totalMem, "ramLibre" to m.availMem, "usoApp" to r.totalMemory() - r.freeMemory(), "sistema" to "Android ${Build.VERSION.RELEASE}")
    }
    /** Mira el primer byte sin sacarlo de la fila: así un mismo puerto entiende http y https. */
    override fun asomar(s: java.net.Socket): Int? {
        val p = try { ParcelFileDescriptor.fromSocket(s) } catch (e: Exception) { return -1 }
        // Hasta Android 9 esto no es una copia: cerrarlo cerraría la conexión, así que se conserva mientras ella viva.
        if (Build.VERSION.SDK_INT < 29) { synchronized(prestados) { prestados[s] = p }; return primerByte(p.fileDescriptor) }
        return p.use { primerByte(it.fileDescriptor) }
    }
    private val prestados = java.util.WeakHashMap<java.net.Socket, ParcelFileDescriptor>()
    private fun primerByte(f: java.io.FileDescriptor): Int {
            val b = ByteArray(1); val fin = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < fin) try {
                val q = android.system.StructPollfd().apply { fd = f; events = android.system.OsConstants.POLLIN.toShort() }
                if (android.system.Os.poll(arrayOf(q), 5000) == 0) continue
                return if (android.system.Os.recvfrom(f, b, 0, 1, android.system.OsConstants.MSG_PEEK, null) <= 0) -1 else b[0].toInt() and 255
            } catch (e: android.system.ErrnoException) { if (e.errno != android.system.OsConstants.EAGAIN && e.errno != android.system.OsConstants.EINTR) return -1 }
        return -1
    }
    override fun registro(t: String) { Log.i("Nimbo", t) }
    override fun alCambiarModo(modo: String) { if (modo == "principal" || modo == "relevo") Servicio.encender(c) else Servicio.apagar(c) }
}
