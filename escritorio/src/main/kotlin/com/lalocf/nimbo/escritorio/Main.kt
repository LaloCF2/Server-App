package com.lalocf.nimbo.escritorio

import com.lalocf.nimbo.core.*
import java.awt.Desktop
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Nimbo en una computadora: mismo motor y misma interfaz que en Android. */
class Compu(private val casa: File, private val prueba: File?) : Plataforma {
    override val datos = File(casa, "datos")
    override val cache = File(casa, "cache")
    override val miNube = File(casa, "Mi nube")
    override val nombreEquipo: String = System.getenv("NIMBO_EQUIPO") ?: System.getenv("COMPUTERNAME") ?: try { java.net.InetAddress.getLocalHost().hostName } catch (_: Exception) { "Mi computadora" }
    override val tipoEquipo = "compu"
    override val gamaBaja = Runtime.getRuntime().maxMemory() < 400_000_000
    override val interno: File? = null

    override fun discos(): List<DiscoFisico> {
        prueba?.let { d -> return d.listFiles()?.filter { it.isDirectory }?.map { DiscoFisico(it, it.name, if (it.name.startsWith("SD")) "sd" else if (it.name.startsWith("USB")) "usb" else "disco", "prueba-" + it.name) } ?: emptyList() }
        val sistema = File(System.getProperty("user.home")).toPath().root
        val win = System.getProperty("os.name").startsWith("Windows")
        return FileSystems.getDefault().fileStores.mapNotNull { fs ->
            val raiz = if (win) Regex("\\(([A-Z]:)\\)").find(fs.toString())?.let { File(it.groupValues[1] + "\\") } else File(fs.toString().substringBefore(" (")).takeIf { it.path.startsWith("/media/") || it.path.startsWith("/run/media/") || it.path.startsWith("/Volumes/") || it.path.startsWith("/mnt/") }
            if (raiz == null || !raiz.canRead() || raiz.toPath() == sistema || !raiz.isDirectory) return@mapNotNull null
            val quitable = try { fs.getAttribute("volume:isRemovable") == true } catch (_: Exception) { false }
            val serie = try { fs.getAttribute("volume:vsn")?.toString() } catch (_: Exception) { null }
            DiscoFisico(raiz, (if (win) fs.name() else raiz.name).ifEmpty { "Disco ${raiz.path.take(1)}" }, if (quitable) "usb" else "disco", "pc-" + (serie ?: raiz.path), fs.isReadOnly)
        }
    }

    override fun miniatura(f: File, tipo: String, lado: Int): ByteArray? {
        if (tipo != "foto") return null
        val i = ImageIO.createImageInputStream(f).use { e ->
            val r = ImageIO.getImageReaders(e).asSequence().firstOrNull() ?: return null
            r.input = e; val p = r.defaultReadParam; val s = maxOf(1, minOf(r.getWidth(0), r.getHeight(0)) / (lado * 2)); p.setSourceSubsampling(s, s, 0, 0); r.read(0, p).also { r.dispose() }
        }
        val k = minOf(1.0, lado.toDouble() / minOf(i.width, i.height).coerceAtLeast(1)); val w = (i.width * k).toInt().coerceAtLeast(1); val h = (i.height * k).toInt().coerceAtLeast(1)
        val o = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); o.createGraphics().apply { color = java.awt.Color(0x8890b8); fillRect(0, 0, w, h); setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); drawImage(i, 0, 0, w, h, null); dispose() }
        val b = ByteArrayOutputStream(); val wr = ImageIO.getImageWritersByFormatName("jpg").next(); wr.output = ImageIO.createImageOutputStream(b)
        wr.write(null, IIOImage(o, null, null), wr.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = .78f }); (wr.output as javax.imageio.stream.ImageOutputStream).flush(); wr.dispose()
        return b.toByteArray()
    }

    override fun salud(): Obj { val r = Runtime.getRuntime(); val so = java.lang.management.ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
        return obj("ramTotal" to so?.totalMemorySize, "ramLibre" to so?.freeMemorySize, "usoApp" to r.totalMemory() - r.freeMemory(), "sistema" to System.getProperty("os.name"), "cpu" to so?.cpuLoad) }
    override fun registro(t: String) = println("[${java.time.LocalTime.now().withNano(0)}] $t")
}

fun main(a: Array<String>) {
    fun op(k: String) = a.find { it.startsWith("--$k=") }?.substringAfter('=')
    System.setProperty("java.awt.headless", (op("abrir") == "no").toString())
    val casa = File(op("casa") ?: File(System.getProperty("user.home"), "Nimbo").path)
    val base = op("puerto")?.toInt() ?: 4848
    val n = Nucleo(Compu(casa, op("discos")?.let(::File)), base + 1, base, base + 2)
    n.iniciar()
    val url = "http://127.0.0.1:${base + 2}/#local=${n.fichaLocal}"
    Files.createDirectories(casa.toPath())
    println("Nimbo está encendido. Ábrelo aquí:\n$url\nPara apagarlo, cierra esta ventana.")
    if (op("abrir") != "no") try { Desktop.getDesktop().browse(URI(url)) } catch (_: Exception) {}
    Runtime.getRuntime().addShutdownHook(Thread { n.guardarYa() })
    Thread.currentThread().join()
}
