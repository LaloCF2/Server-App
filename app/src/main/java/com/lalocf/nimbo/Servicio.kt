package com.lalocf.nimbo

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log

/** Mantiene viva la nube con la pantalla apagada. */
class Servicio : Service() {
    private var cpu: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var difusion: WifiManager.MulticastLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val m = nimbo.nucleo.modo
        val aviso = aviso(m)
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, aviso)
        if (m != "principal" && m != "relevo") { stopSelf(); return START_NOT_STICKY }
        candados(m == "principal" && gustos.getBoolean("despierto", true))
        return START_STICKY
    }

    @Suppress("DEPRECATION")
    private fun candados(fuerte: Boolean) {
        soltar(); val w = applicationContext.getSystemService(WifiManager::class.java)
        difusion = w.createMulticastLock("nimbo").apply { setReferenceCounted(false); acquire() }
        if (!fuerte) return
        cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nimbo:nube").apply { setReferenceCounted(false); acquire() }
        wifi = w.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "nimbo").apply { setReferenceCounted(false); acquire() }
    }
    private fun soltar() { cpu?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() }; difusion?.let { if (it.isHeld) it.release() }; cpu = null; wifi = null; difusion = null }

    private fun aviso(m: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("nube", "Tu nube encendida", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, Pantalla::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "nube").setSmallIcon(R.drawable.aviso).setColor(0xFFE4007C.toInt()).setContentTitle(if (m == "relevo") "Este dispositivo es el relevo" else "Tu nube está encendida")
            .setContentText(if (m == "relevo") "Se mantiene igual que el principal" else "Toca para abrirla").setContentIntent(abrir).setOngoing(true).setShowWhen(false).build()
    }

    override fun onDestroy() { soltar(); super.onDestroy() }

    companion object {
        fun encender(c: Context) = try { c.startForegroundService(Intent(c, Servicio::class.java)) } catch (e: Exception) { Log.w("Nimbo", "Servicio: $e") }
        fun apagar(c: Context) = c.stopService(Intent(c, Servicio::class.java))
    }
}

/** Al reiniciar el teléfono o actualizar la app, la nube vuelve sola. */
class Arranque : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!c.gustos.getBoolean("arranque", true)) return
        val m = c.nimbo.nucleo.modo
        if (m == "principal" || m == "relevo") Servicio.encender(c)
    }
}
