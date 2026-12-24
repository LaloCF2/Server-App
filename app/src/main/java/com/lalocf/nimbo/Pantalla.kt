package com.lalocf.nimbo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.*
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.content.FileProvider
import com.lalocf.nimbo.core.*
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/** La ventana de la app: enseña la interfaz de este aparato o la de la nube en otro dispositivo. */
class Pantalla : Activity() {
    private lateinit var marco: FrameLayout
    private lateinit var web: WebView
    private var elegir: ValueCallback<Array<Uri>>? = null
    private var completa: View? = null
    private var salirCompleta: WebChromeClient.CustomViewCallback? = null
    @Volatile private var remota: String? = null
    @Volatile private var huella = ""
    @Volatile private var ficha = ""
    private var esperaPermiso = false
    private val propia get() = "http://127.0.0.1:${nimbo.nucleo.puertoPropio}"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        marco = FrameLayout(this); marco.setBackgroundResource(R.color.fondo); setContentView(marco)
        crearWeb(); casa(gustos.getString("paso", "") ?: ""); gustos.edit().remove("paso").apply(); compartido(intent)
        if (nimbo.nucleo.modo.let { it == "principal" || it == "relevo" }) Servicio.encender(this)
        if (gustos.getBoolean("fotos", false)) RespaldoFotos.programar(this)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun crearWeb() {
        web = WebView(this); web.setBackgroundColor(Color.TRANSPARENT); marco.addView(web, FrameLayout.LayoutParams(-1, -1))
        web.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; mediaPlaybackRequiresUserGesture = false; allowFileAccess = false; allowContentAccess = false; textZoom = (resources.configuration.fontScale * 100).toInt().coerceIn(85, 130) }
        CookieManager.getInstance().setAcceptCookie(true)
        web.addJavascriptInterface(Puente(), "Nativo")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url.toString(); if (mia(u)) return false
                if (r.isForMainFrame && (u.startsWith("https://") || u.startsWith("http://"))) try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: ActivityNotFoundException) {}
                return true
            }
            // El certificado lo firma tu propia nube: se acepta solo si es exactamente el suyo.
            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                val der = SslCertificate.saveState(e.certificate)?.getByteArray("x509-certificate")
                if (der != null && huella.isNotEmpty() && mia(e.url) && Cripto.igual(Cripto.hex(Cripto.sha(der)), huella)) h.proceed() else h.cancel()
            }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame && remota != null) casa() }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { marco.removeView(web); web.destroy(); crearWeb(); casa(); return true }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, c: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                elegir?.onReceiveValue(null); elegir = c
                val tipos = p.acceptTypes.flatMap { it.split(',') }.map { it.trim() }.filter { '/' in it }
                val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(if (tipos.size == 1) tipos[0] else "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                if (tipos.size > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, tipos.toTypedArray())
                return try { startActivityForResult(i, 3); true } catch (e: ActivityNotFoundException) { elegir = null; false }
            }
            override fun onShowCustomView(v: View, c: CustomViewCallback) { completa = v; salirCompleta = c; marco.addView(v, FrameLayout.LayoutParams(-1, -1)); v.setBackgroundColor(Color.BLACK); barras(false); requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
            override fun onHideCustomView() { completa?.let(marco::removeView); completa = null; barras(true); requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
        web.setDownloadListener { u, _, disp, mime, _ -> bajar(u, nombreDe(disp, u), mime ?: "application/octet-stream", false) }
    }

    @Suppress("DEPRECATION")
    private fun barras(ver: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.let { if (ver) it.show(WindowInsets.Type.systemBars()) else it.hide(WindowInsets.Type.systemBars()) }
        else window.decorView.systemUiVisibility = if (ver) 0 else View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    private fun mia(u: String): Boolean { val r = remota; return u == propia || u.startsWith("$propia/") || (r != null && (u == r || u.startsWith("$r/"))) }

    private fun casa(paso: String = "") {
        remota = null; val cm = CookieManager.getInstance()
        cm.setCookie(propia, "nimbo_local=${nimbo.nucleo.fichaLocal}; Path=/; SameSite=Strict"); cm.flush()
        web.loadUrl("$propia/" + if (paso.isEmpty()) "" else "#paso=$paso")
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); compartido(i) }
    override fun onResume() {
        super.onResume()
        if (esperaPermiso && Permisos.archivos(this) && Build.VERSION.SDK_INT >= 30 && !nimbo.nacioConPermiso) reiniciar()
    }

    /** Android solo deja leer memorias USB a procesos que nacieron con el permiso ya dado. */
    private fun reiniciar() {
        nimbo.nucleo.guardarYa()
        startActivity(Intent.makeRestartActivityTask(packageManager.getLaunchIntentForPackage(packageName)!!.component)); Runtime.getRuntime().exit(0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (completa != null) { salirCompleta?.onCustomViewHidden(); return }
        web.evaluateJavascript("window.atras?window.atras():false") { if (it != "true") { if (remota != null && nimbo.nucleo.modo == "relevo") casa() else moveTaskToBack(true) } }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        if (q != 3) return
        val l = ArrayList<Uri>(); if (r == RESULT_OK && d != null) { d.clipData?.let { c -> for (i in 0 until c.itemCount) l.add(c.getItemAt(i).uri) }; if (l.isEmpty()) d.data?.let(l::add) }
        elegir?.onReceiveValue(if (l.isEmpty()) null else l.toTypedArray()); elegir = null
    }
    override fun onRequestPermissionsResult(q: Int, p: Array<String>, r: IntArray) { if (q == 2) RespaldoFotos.programar(this) }
    override fun onDestroy() { marco.removeAllViews(); web.destroy(); super.onDestroy() }

    private fun dice(t: String) = runOnUiThread { Toast.makeText(this, t, Toast.LENGTH_LONG).show() }

    // ---- Descargas: DownloadManager no acepta el certificado de tu nube, así que las hace la app ----

    private fun nombreDe(disp: String?, u: String): String {
        Regex("filename\\*=UTF-8''([^;]+)").find(disp ?: "")?.let { return Uri.decode(it.groupValues[1]) }
        return Regex("filename=\"?([^\";]+)").find(disp ?: "")?.groupValues?.get(1) ?: Uri.parse(u).getQueryParameter("p")?.substringAfterLast('/') ?: "archivo"
    }

    private fun conexion(u: String): HttpURLConnection {
        val r = remota
        if (r != null && u.startsWith("$r/")) return Remoto(r, huella, "").conexion("GET", u.removePrefix(r), 60_000).also { c -> CookieManager.getInstance().getCookie(r)?.let { c.setRequestProperty("Cookie", it) } }
        return (URL(u).openConnection() as HttpURLConnection).apply { setRequestProperty("Cookie", "nimbo_local=${nimbo.nucleo.fichaLocal}"); readTimeout = 60_000 }
    }

    private fun bajar(u: String, nombre: String, mime: String, abrir: Boolean) {
        if (!mia(u)) return
        val limpio = nombre.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        dice(if (abrir) "Preparando $limpio" else "Descargando $limpio")
        Thread({
            try {
                val c = conexion(u); if (c.responseCode != 200) throw Exception("La nube contestó ${c.responseCode}")
                val tipo = MimeTypeMap.getSingleton().getMimeTypeFromExtension(limpio.substringAfterLast('.', "").lowercase()) ?: mime.substringBefore(';')
                if (abrir) {
                    val d = File(cacheDir, "abrir").apply { deleteRecursively(); mkdirs() }; val f = File(d, limpio); f.outputStream().use { copia(c, it) }
                    val uri = FileProvider.getUriForFile(this, "$packageName.archivos", f)
                    runOnUiThread { try { startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, tipo).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), limpio)) } catch (e: ActivityNotFoundException) { dice("No hay una app que abra este archivo") } }
                } else if (Build.VERSION.SDK_INT >= 29) {
                    val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, limpio); put(MediaStore.MediaColumns.MIME_TYPE, tipo); put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nimbo"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw Exception("No se pudo crear el archivo")
                    try { contentResolver.openOutputStream(uri)!!.use { copia(c, it) } } catch (e: Exception) { contentResolver.delete(uri, null, null); throw e }
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); dice("$limpio está en Descargas, carpeta Nimbo")
                } else {
                    if (!Permisos.archivos(this)) { runOnUiThread { Permisos.pedirArchivos(this) }; throw Exception("Da el permiso de almacenamiento e intenta otra vez") }
                    @Suppress("DEPRECATION") val d = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Nimbo"); d.mkdirs(); File(d, limpio).outputStream().use { copia(c, it) }; dice("$limpio está en Descargas, carpeta Nimbo")
                }
            } catch (e: Exception) { dice("No se pudo descargar: ${e.message}") }
        }, "nimbo-baja").start()
    }
    private fun copia(c: HttpURLConnection, o: OutputStream) { val t = c.contentLengthLong; var n = 0L; c.inputStream.use { i -> val b = ByteArray(128 * 1024); while (true) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k } }; if (t >= 0 && n < t) throw Exception("se cortó la conexión") }

    // ---- "Compartir" desde otra app ----

    private fun compartido(i: Intent?) {
        if (i == null || (i.action != Intent.ACTION_SEND && i.action != Intent.ACTION_SEND_MULTIPLE) || i.getBooleanExtra("hecho", false)) return
        i.putExtra("hecho", true); val n = nimbo.nucleo; if (n.modo != "principal" && n.modo != "cliente") return dice("Primero conecta la app a tu nube")
        val l = ArrayList<Uri>(); i.clipData?.let { c -> for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let(l::add) }; val texto = i.getStringExtra(Intent.EXTRA_TEXT)
        if (l.isEmpty() && texto == null) return
        dice("Subiendo a tu nube…")
        Thread({
            try {
                val r = if (n.modo == "cliente") { val v = n.equipo.leer { LinkedHashMap(it.hijo("vinculo")) }; n.localizar(v.txt("id"), v.txt("huella"), v.txt("ficha"), (v["urls"] as? List<*>)?.filterIsInstance<String>() ?: emptyList())?.first ?: throw Exception("no encuentro tu nube") } else null
                if (l.isEmpty()) { if (r != null) r.pedir("POST", "/api/nota", obj("texto" to texto)) else n.estado.cambiar { e -> e.hijos("notas").add(0, obj("id" to Cripto.ficha(6), "texto" to texto, "f" to System.currentTimeMillis())) }; dice("Guardado en el Portapapeles de tu nube"); return@Thread }
                for (u in l) {
                    var nom = "archivo"; contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) nom = it.getString(0) ?: nom }
                    nom = n.archivos.nombreBueno(nom); val t = File(File(cacheDir, "subir").apply { mkdirs() }, nom)
                    try {
                        contentResolver.openInputStream(u)!!.use { e -> t.outputStream().use { e.copyTo(it, 128 * 1024) } }
                        if (r != null) r.subirArchivo(t, "nube", "/Compartido", nom, "") else { val d = File(n.plataforma.miNube, "Compartido"); d.mkdirs(); n.archivos.copiarArchivo(t, n.archivos.libre(d, nom), null); n.indice.tocar("nube", "/Compartido") }
                    } finally { t.delete() }
                }
                dice(if (l.size == 1) "Subido a la carpeta Compartido" else "${l.size} archivos en la carpeta Compartido")
            } catch (e: Exception) { dice("No se pudo subir: ${e.message}") }
        }, "nimbo-comparte").start()
    }

    /** Lo que la interfaz puede pedirle al teléfono. Solo la ven la página propia y la de tu nube. */
    @Suppress("unused")
    inner class Puente {
        @JavascriptInterface fun tienePermisos() = Permisos.archivos(this@Pantalla)
        @JavascriptInterface fun pedirPermisos(paso: String) { gustos.edit().putString("paso", paso.take(20)).commit(); runOnUiThread { esperaPermiso = true; Permisos.pedirArchivos(this@Pantalla) } }
        @JavascriptInterface fun abrir(url: String, h: String, f: String) = runOnUiThread {
            if (!Regex("https://[^/]+").matches(url)) return@runOnUiThread
            remota = url; huella = h; ficha = f
            if (f.isNotEmpty()) CookieManager.getInstance().let { it.setCookie(url, "nimbo=$f; Path=/; Secure; HttpOnly; SameSite=Strict"); it.flush() }
            web.loadUrl("$url/")
        }
        @JavascriptInterface fun casa() = runOnUiThread { this@Pantalla.casa() }
        @JavascriptInterface fun almacenamiento() = runOnUiThread { try { startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        @JavascriptInterface fun abrirCon(ruta: String, nombre: String) = bajar((remota ?: propia) + ruta, nombre, "application/octet-stream", true)
        @JavascriptInterface fun ajustes(): String = Json.escribir(if (remota != null) null else obj("arranque" to gustos.getBoolean("arranque", true), "despierto" to gustos.getBoolean("despierto", true), "bateria" to Permisos.bateriaLibre(this@Pantalla)))
        @JavascriptInterface fun ajustar(k: String, v: Boolean) { if (k == "arranque" || k == "despierto") { gustos.edit().putBoolean(k, v).apply(); if (k == "despierto") Servicio.encender(this@Pantalla) } }
        @SuppressLint("BatteryLife")
        @JavascriptInterface fun bateria() = runOnUiThread { try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) } catch (_: Exception) {} }
        @JavascriptInterface fun apagar() { nimbo.nucleo.detener(); Servicio.apagar(this@Pantalla); runOnUiThread { finishAndRemoveTask() }; Thread { Thread.sleep(600); Runtime.getRuntime().exit(0) }.start() }
        @JavascriptInterface fun respaldo(): String = Json.escribir(if (nimbo.nucleo.modo != "cliente") null else obj("si" to gustos.getBoolean("fotos", false), "wifi" to gustos.getBoolean("fotosWifi", true), "detalle" to if (gustos.getBoolean("fotos", false)) (if (Permisos.fotos(this@Pantalla)) gustos.getString("fotosDetalle", "Empieza en un momento") else "Falta el permiso de fotos") else "Tus fotos y videos nuevos suben solos a tu nube"))
        @JavascriptInterface fun respaldar(si: Boolean, wifi: Boolean) = runOnUiThread { gustos.edit().putBoolean("fotos", si).putBoolean("fotosWifi", wifi).apply(); if (si && !Permisos.fotos(this@Pantalla)) Permisos.pedirFotos(this@Pantalla) else RespaldoFotos.programar(this@Pantalla) }
        @JavascriptInterface fun listo() = runOnUiThread { if (Build.VERSION.SDK_INT >= 33 && !Permisos.tiene(this@Pantalla, Manifest.permission.POST_NOTIFICATIONS) && remota == null && !gustos.getBoolean("pidioAvisos", false)) { gustos.edit().putBoolean("pidioAvisos", true).apply(); requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4) } }
        /** El modo que tiene puesto el teléfono, preguntado directo al sistema. */
        @JavascriptInterface fun noche() = esNoche()
        @JavascriptInterface fun pintar(color: String, noche: Boolean) { val c = try { Color.parseColor(color) } catch (_: Exception) { return }; runOnUiThread { pintarBarras(c, noche) } }
    }

    private fun esNoche() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); setTheme(R.style.Tema); web.evaluateJavascript("window.Tema&&Tema.aplica()", null) }

    @Suppress("DEPRECATION")
    private fun pintarBarras(c: Int, noche: Boolean) {
        window.statusBarColor = c; window.navigationBarColor = c; marco.setBackgroundColor(c)
        window.decorView.systemUiVisibility = if (noche) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 27) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
    }
}
