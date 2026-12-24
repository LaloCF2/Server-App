package com.lalocf.nimbo.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.*
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.*
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.*

object Cripto {
    private val azar = SecureRandom()
    const val VUELTAS = 120_000

    fun bytes(n: Int) = ByteArray(n).also { azar.nextBytes(it) }
    fun ficha(n: Int = 32): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes(n))
    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun de64(s: String): ByteArray = Base64.getDecoder().decode(s)
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    fun sha(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    fun sha(s: String): String = hex(sha(s.toByteArray()))
    fun igual(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun derivar(clave: String, sal: ByteArray, vueltas: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(clave.toCharArray(), sal, vueltas, 256)).encoded

    /** AES-256-GCM. El resultado lleva el IV (12 bytes) al frente. */
    fun cifrar(llave: ByteArray, datos: ByteArray): ByteArray {
        val iv = bytes(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(llave, "AES"), GCMParameterSpec(128, iv))
        return iv + c.doFinal(datos)
    }

    fun descifrar(llave: ByteArray, datos: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(llave, "AES"), GCMParameterSpec(128, datos, 0, 12))
        return c.doFinal(datos, 12, datos.size - 12)
    }

    // ---- Certificado propio: viaja con la nube, por eso la app la reconoce en cualquier dispositivo ----

    class Identidad(val cert: ByteArray, val llave: ByteArray) {
        val huella: String by lazy { hex(sha(cert)) }
    }

    fun nuevaIdentidad(nombre: String, hosts: List<String>): Identidad {
        val g = KeyPairGenerator.getInstance("EC"); g.initialize(ECGenParameterSpec("secp256r1"), azar)
        val par = g.generateKeyPair()
        val alg = Der.sec(Der.oid(1, 2, 840, 10045, 4, 3, 2))
        val quien = Der.sec(Der.set(Der.sec(Der.oid(2, 5, 4, 3), Der.utf8(nombre))))
        val hoy = System.currentTimeMillis()
        val validez = Der.sec(Der.fecha(hoy - 86_400_000L), Der.fecha(hoy + 3650L * 86_400_000L))
        val san = Der.sec(*hosts.map { Der.tlv(0x82, it.toByteArray()) }.toTypedArray())
        val ext = Der.tlv(0xA3, Der.sec(
            Der.sec(Der.oid(2, 5, 29, 17), Der.tlv(4, san)),
            Der.sec(Der.oid(2, 5, 29, 37), Der.tlv(4, Der.sec(Der.oid(1, 3, 6, 1, 5, 5, 7, 3, 1)))),
        ))
        val tbs = Der.sec(
            Der.tlv(0xA0, Der.ent(BigInteger.valueOf(2))), Der.ent(BigInteger(1, bytes(15)).add(BigInteger.ONE)),
            alg, quien, validez, quien, par.public.encoded, ext,
        )
        val f = Signature.getInstance("SHA256withECDSA").run { initSign(par.private); update(tbs); sign() }
        return Identidad(Der.sec(tbs, alg, Der.tlv(3, byteArrayOf(0) + f)), par.private.encoded)
    }

    fun contextoServidor(id: Identidad): SSLContext {
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(id.cert))
        val priv = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(id.llave))
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        ks.setKeyEntry("nube", priv, "nimbo".toCharArray(), arrayOf(cert))
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, "nimbo".toCharArray()) }
        return SSLContext.getInstance("TLS").apply { init(km.keyManagers, null, azar) }
    }

    /**
     * Cliente que solo acepta el certificado con esa huella. Con [huella] nula acepta el que venga y avisa cuál fue:
     * sirve únicamente para la primera vez que se enlaza un dispositivo.
     */
    fun contextoCliente(huella: String?, vista: (String) -> Unit = {}): SSLContext {
        val tm = object : X509ExtendedTrustManager() {
            fun ver(c: Array<out X509Certificate>) {
                val h = hex(sha(c[0].encoded))
                if (huella != null && !igual(h, huella)) throw java.security.cert.CertificateException("No es tu nube")
                vista(h)
            }
            override fun checkServerTrusted(c: Array<out X509Certificate>, a: String) = ver(c)
            override fun checkServerTrusted(c: Array<out X509Certificate>, a: String, s: java.net.Socket?) = ver(c)
            override fun checkServerTrusted(c: Array<out X509Certificate>, a: String, e: SSLEngine?) = ver(c)
            override fun checkClientTrusted(c: Array<out X509Certificate>, a: String) = throw java.security.cert.CertificateException()
            override fun checkClientTrusted(c: Array<out X509Certificate>, a: String, s: java.net.Socket?) = throw java.security.cert.CertificateException()
            override fun checkClientTrusted(c: Array<out X509Certificate>, a: String, e: SSLEngine?) = throw java.security.cert.CertificateException()
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        return SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), azar) }
    }

    private object Der {
        fun tlv(t: Int, d: ByteArray): ByteArray {
            val o = ByteArrayOutputStream(); o.write(t)
            when {
                d.size < 128 -> o.write(d.size)
                d.size < 256 -> { o.write(0x81); o.write(d.size) }
                else -> { o.write(0x82); o.write(d.size shr 8); o.write(d.size and 255) }
            }
            o.write(d); return o.toByteArray()
        }
        fun junta(p: Array<out ByteArray>) = ByteArrayOutputStream().also { o -> p.forEach { o.write(it) } }.toByteArray()
        fun sec(vararg p: ByteArray) = tlv(0x30, junta(p))
        fun set(vararg p: ByteArray) = tlv(0x31, junta(p))
        fun ent(n: BigInteger) = tlv(2, n.toByteArray())
        fun utf8(s: String) = tlv(12, s.toByteArray())
        fun fecha(ms: Long): ByteArray {
            val f = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
            return if (f.substring(0, 4).toInt() < 2050) tlv(0x17, f.substring(2).toByteArray()) else tlv(0x18, f.toByteArray())
        }
        fun oid(vararg n: Int): ByteArray {
            val o = ByteArrayOutputStream(); o.write(n[0] * 40 + n[1])
            for (x in n.drop(2)) {
                val p = ArrayList<Int>(); var v = x
                do { p.add(0, v and 127); v = v shr 7 } while (v > 0)
                p.forEachIndexed { i, b -> o.write(if (i < p.size - 1) b or 128 else b) }
            }
            return tlv(6, o.toByteArray())
        }
    }
}
