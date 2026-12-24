package com.lalocf.nimbo.core

import java.io.File

/** Lo que cambia entre un teléfono Android y una computadora. Todo lo demás es igual en los dos. */
interface Plataforma {
    /** Carpeta privada de la app: aquí vive la llave de la nube. */
    val datos: File
    /** Miniaturas e índices: se puede borrar sin perder nada. */
    val cache: File
    /** Carpeta visible donde se guarda "Mi nube". */
    val miNube: File
    val nombreEquipo: String
    /** telefono, tablet, tele o compu */
    val tipoEquipo: String
    val gamaBaja: Boolean
    /** Almacenamiento completo del dispositivo, si se puede ofrecer. */
    val interno: File?
    fun discos(): List<DiscoFisico>
    /** JPEG o PNG de máximo [lado] pixeles, o null si no se puede. */
    fun miniatura(f: File, tipo: String, lado: Int): ByteArray?
    /** Batería, temperatura, memoria… lo que el sistema quiera contar. */
    fun salud(): Obj
    fun registro(t: String)
    /** Mira el primer byte que llegó sin consumirlo (-1 si se cerró). Null si el sistema no sabe hacerlo. */
    fun asomar(s: java.net.Socket): Int? = null
    /** La nube cambió de papel (principal, relevo, cliente, nada). */
    fun alCambiarModo(modo: String) {}
}

/** Un disco conectado, tal como lo ve el sistema. [huella] identifica la partición. */
class DiscoFisico(val raiz: File, val nombre: String, val tipo: String, val huella: String, val soloLectura: Boolean = false)

/** Clases de archivo. Su orden es el de los colores de la interfaz. */
object Clase {
    private val ext: Map<String, String> = HashMap<String, String>().apply {
        fun p(c: String, s: String) = s.split(' ').forEach { put(it, c) }
        p("foto", "jpg jpeg png gif webp heic heif bmp avif dng tif tiff svg ico")
        p("video", "mp4 mkv webm mov avi 3gp m4v ts wmv flv mpg mpeg")
        p("musica", "mp3 m4a ogg opus flac wav aac wma mid amr")
        p("doc", "pdf doc docx xls xlsx ppt pptx odt ods odp txt md csv rtf epub")
        p("codigo", "lua json xml html htm css js ts kt java py c cpp h hx hxs sh bat ini cfg yml yaml toml gradle properties frag vert glsl log srt vtt php sql fnt atlas")
        p("zip", "zip rar 7z tar gz xz bz2 iso img")
        p("app", "apk apks xapk aab exe msi ipa jar deb")
    }.also { it["ts"] = "video" }
    fun ext(n: String) = n.substringAfterLast('.', "").lowercase()
    fun de(n: String): String = ext[ext(n)] ?: "otro"

    private val mime = mapOf(
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif", "webp" to "image/webp", "heic" to "image/heic",
        "heif" to "image/heif", "bmp" to "image/bmp", "avif" to "image/avif", "svg" to "image/svg+xml", "ico" to "image/x-icon",
        "mp4" to "video/mp4", "m4v" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "mov" to "video/mp4", "3gp" to "video/3gpp", "ts" to "video/mp2t",
        "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "ogg" to "audio/ogg", "opus" to "audio/ogg", "flac" to "audio/flac", "wav" to "audio/wav", "aac" to "audio/aac",
        "pdf" to "application/pdf", "zip" to "application/zip", "apk" to "application/vnd.android.package-archive", "woff2" to "font/woff2",
        "css" to "text/css; charset=utf-8", "js" to "application/javascript; charset=utf-8", "html" to "text/html; charset=utf-8",
    )
    fun mime(n: String) = mime[ext(n)] ?: "application/octet-stream"
    /** Para archivos de la persona: nada que el navegador pueda ejecutar con permisos de la nube. */
    fun mimeSeguro(n: String): String = when (val c = de(n)) {
        "codigo" -> "text/plain; charset=utf-8"
        "doc" -> if (ext(n) in setOf("txt", "md", "csv")) "text/plain; charset=utf-8" else mime(n)
        else -> if (c == "otro") "application/octet-stream" else mime(n)
    }
}
