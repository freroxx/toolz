package com.frerox.toolz.data.webtoapp.build

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class ApkSignerServiceTest {

    @Test
    fun `signs patched template apk with generated debug p12`() {
        val templateApk = File("../webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
            .takeIf { it.exists() }
            ?: File("webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
        if (!templateApk.exists()) return

        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val cert = generateCert(kp)
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry("toolzdebug", kp.private, "pass".toCharArray(), arrayOf(cert))
        val p12Bytes = ByteArrayOutputStream().also { ks.store(it, "pass".toCharArray()) }.toByteArray()

        val loadedKs = KeyStore.getInstance("PKCS12").apply {
            load(ByteArrayInputStream(p12Bytes), "pass".toCharArray())
        }
        val key = loadedKs.getKey("toolzdebug", "pass".toCharArray()) as PrivateKey
        val chain = loadedKs.getCertificateChain("toolzdebug").map { it as X509Certificate }

        val entries = mutableListOf<ApkEntryData>()
        ZipInputStream(templateApk.inputStream().buffered()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (!e.isDirectory) {
                    entries.add(ApkEntryData(e.name, zis.readBytes(), e.method == ZipEntry.STORED))
                }
                zis.closeEntry()
            }
        }

        val aligned = File.createTempFile("aligned", ".apk")
        val signed = File.createTempFile("signed", ".apk")
        try {
            ZipAligner.writeAlignedApk(aligned, entries)
            val signerConfig = ApkSigner.SignerConfig.Builder("TOOLZ_DEBUG", key, chain).build()
            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(aligned)
                .setOutputApk(signed)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .build()
                .sign()

            val verified = ApkVerifier.Builder(signed).build().verify()
            assertTrue("APK verification failed: ${verified.errors}", verified.isVerified)
        } finally {
            aligned.delete()
            signed.delete()
        }
    }

    private fun generateCert(keyPair: KeyPair): X509Certificate {
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 25L * 365L * 86_400_000L)
        val sigAlgId = derSeq(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00),
        )
        val nameDer = derSeq(derSet(derSeq(derOid(byteArrayOf(0x55, 0x04, 0x03)), derTag(0x0C, "Toolz".toByteArray()))))
        val validity = derSeq(derTime(notBefore), derTime(notAfter))
        val version = byteArrayOf(0xA0.toByte(), 0x03, 0x02, 0x01, 0x02)
        val tbsCert = derSeq(version, derTag(0x02, serial.toByteArray()), sigAlgId, nameDer, validity, nameDer, keyPair.public.encoded)
        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(keyPair.private)
            update(tbsCert)
        }.sign()
        val certDer = derSeq(tbsCert, sigAlgId, derTag(0x03, byteArrayOf(0x00) + sig))
        return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> { out.write(0x81); out.write(len) }
            else -> { out.write(0x82); out.write((len ushr 8) and 0xFF); out.write(len and 0xFF) }
        }
        out.write(content)
        return out.toByteArray()
    }
    private fun derSeq(vararg items: ByteArray) = derTag(0x30, ByteArrayOutputStream().apply { items.forEach(::write) }.toByteArray())
    private fun derSet(vararg items: ByteArray) = derTag(0x31, ByteArrayOutputStream().apply { items.forEach(::write) }.toByteArray())
    private fun derOid(bytes: ByteArray) = derTag(0x06, bytes)
    private fun derTime(date: Date): ByteArray {
        val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = date }
        val year = cal.get(java.util.Calendar.YEAR)
        return if (year in 1950..2049) {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
        } else {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            derTag(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
        }
    }
}
