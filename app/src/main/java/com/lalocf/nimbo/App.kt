package com.lalocf.nimbo

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.lalocf.nimbo.core.Nucleo

class App : Application() {
    lateinit var nucleo: Nucleo; private set
    lateinit var telefono: Telefono; private set
    /** El permiso para ver USB se decide al nacer el proceso: si llegó después, hay que reiniciar la app. */
    var nacioConPermiso = false; private set

    override fun onCreate() {
        super.onCreate()
        nacioConPermiso = Permisos.archivos(this)
        telefono = Telefono(this)
        nucleo = Nucleo(telefono)
        nucleo.iniciar()
        if (BuildConfig.DEBUG) Log.i("Nimbo", "local=${nucleo.fichaLocal}")
        val f = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL).forEach(::addAction)
            addDataScheme("file")
        }
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Thread { nucleo.discosCambiaron() }.start() } }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_EXPORTED) else registerReceiver(r, f)
    }
}

val Context.nimbo get() = applicationContext as App
val Context.gustos get() = applicationContext.getSharedPreferences("equipo", Context.MODE_PRIVATE)!!
