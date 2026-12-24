package com.lalocf.nimbo

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings

object Permisos {
    fun tiene(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun archivos(c: Context) = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else tiene(c, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    fun pedirArchivos(a: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            try { a.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${a.packageName}"))) }
            catch (e: Exception) { try { a.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (_: Exception) {} }
        } else a.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE), 1)
    }

    fun bateriaLibre(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun fotos(c: Context) = if (Build.VERSION.SDK_INT >= 33) tiene(c, Manifest.permission.READ_MEDIA_IMAGES) && tiene(c, Manifest.permission.READ_MEDIA_VIDEO) || archivos(c)
        else tiene(c, Manifest.permission.READ_EXTERNAL_STORAGE)

    fun pedirFotos(a: Activity) = a.requestPermissions(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 2)
}
