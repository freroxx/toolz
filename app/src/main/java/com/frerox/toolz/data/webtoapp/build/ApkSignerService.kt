/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.UnrecoverableKeyException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class SigningMaterial(
    val privateKey: PrivateKey,
    val certificates: List<X509Certificate>,
    val isDebug: Boolean,
)

@Singleton
class ApkSignerService @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val DEBUG_ALIAS = "toolzdebug"
        private const val DEBUG_PASS = "toolz-local-debug"
        private const val AES_KEY_ALIAS = "toolz_webtoapp_ks_aes"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }

    private val baseDir: File
        get() = File(context.filesDir, "webtoapp/keystores").apply { mkdirs() }

    private val debugKsFile: File
        get() = File(baseDir, "debug.p12")

    private val encryptedReleaseKsFile: File
        get() = File(baseDir, "release_ks.enc")

    fun hasDebugKeystore(): Boolean = debugKsFile.exists()

    fun hasEncryptedReleaseKeystore(): Boolean = encryptedReleaseKsFile.exists()

    fun deleteReleaseKeystore() {
        if (encryptedReleaseKsFile.exists()) {
            encryptedReleaseKsFile.delete()
        }
    }

    fun getDebugCertSha256(): String = runCatching {
        val cert = getOrCreateDebugSigningMaterial().certificates.firstOrNull() ?: return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        digest.joinToString(":") { "%02X".format(it) }.take(29) + "…"
    }.getOrDefault("")

    fun generateAndStoreReleaseKeystore(
        commonName: String,
        organization: String,
        password: String,
        alias: String = "release",
    ): ByteArray {
        require(password.length >= 6) { "Password must be at least 6 characters" }
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val safeCn = commonName.ifBlank { "Toolz App" }
        val safeOrg = organization.ifBlank { "Toolz" }
        val cert = generateSelfSignedCert(kp, "CN=$safeCn, O=$safeOrg")
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry(alias, kp.private, password.toCharArray(), arrayOf(cert))
        val p12Bytes = ByteArrayOutputStream().also { ks.store(it, password.toCharArray()) }.toByteArray()
        importAndEncryptReleaseKeystore(p12Bytes, password, alias)
        return p12Bytes
    }

    fun getOrCreateDebugSigningMaterial(): SigningMaterial {
        if (debugKsFile.exists()) {
            val existing = runCatching {
                loadP12(debugKsFile.readBytes(), DEBUG_PASS, DEBUG_ALIAS, isDebug = true)
            }.getOrNull()
            val cert = existing?.certificates?.firstOrNull()
            if (existing != null && cert != null && cert.notAfter.after(Date())) {
                return existing
            }
            debugKsFile.delete()
        }
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val cert = generateSelfSignedCert(kp, "CN=Toolz WebToApp Debug, O=Toolz, C=US")
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry(DEBUG_ALIAS, kp.private, DEBUG_PASS.toCharArray(), arrayOf(cert))
        val bytes = ByteArrayOutputStream().also { ks.store(it, DEBUG_PASS.toCharArray()) }.toByteArray()
        writeBytesAtomically(debugKsFile, bytes)
        return loadP12(bytes, DEBUG_PASS, DEBUG_ALIAS, isDebug = true)
    }

    fun exportDebugKeystore(dest: OutputStream, exportPassword: String) {
        require(exportPassword.length >= 6) { "Export password must be at least 6 characters" }
        val material = getOrCreateDebugSigningMaterial()
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry(
            DEBUG_ALIAS,
            material.privateKey,
            exportPassword.toCharArray(),
            material.certificates.toTypedArray(),
        )
        ks.store(dest, exportPassword.toCharArray())
    }

    fun importDebugKeystore(p12Bytes: ByteArray, password: String) {
        val material = loadP12(p12Bytes, password, null, isDebug = true)
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        ks.setKeyEntry(
            DEBUG_ALIAS,
            material.privateKey,
            DEBUG_PASS.toCharArray(),
            material.certificates.toTypedArray(),
        )
        val outBytes = ByteArrayOutputStream().also { ks.store(it, DEBUG_PASS.toCharArray()) }.toByteArray()
        writeBytesAtomically(debugKsFile, outBytes)
    }

    fun exportReleaseKeystore(dest: OutputStream, password: String, alias: String?) {
        val material = loadEncryptedReleaseSigningMaterial(password, alias)
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        val targetAlias = alias?.takeIf { it.isNotBlank() } ?: "release"
        ks.setKeyEntry(
            targetAlias,
            material.privateKey,
            password.toCharArray(),
            material.certificates.toTypedArray(),
        )
        ks.store(dest, password.toCharArray())
    }

    fun importAndEncryptReleaseKeystore(p12Bytes: ByteArray, password: String, alias: String?): List<String> {
        require(p12Bytes.isNotEmpty()) { "Selected keystore file is empty or corrupted" }
        val ks = loadKeyStoreWithFallback(p12Bytes, password)
        val aliases = ks.aliases().toList().filter { ks.isKeyEntry(it) }
        require(aliases.isNotEmpty()) { "Keystore contains no private key entries" }
        val chosenAlias = alias?.takeIf { it.isNotBlank() } ?: aliases.first()
        require(chosenAlias in aliases) { "Alias '$chosenAlias' not found in keystore" }
        try {
            ks.getKey(chosenAlias, password.toCharArray()) ?: error("Unable to unlock key '$chosenAlias'")
        } catch (e: UnrecoverableKeyException) {
            throw IllegalArgumentException("Incorrect key password for alias '$chosenAlias'", e)
        }

        // Normalize into clean PKCS12 bytes so any BKS/mixed keystore works consistently later
        val normalizedBytes = ByteArrayOutputStream().also { out ->
            val cleanKs = KeyStore.getInstance("PKCS12").apply { load(null, null) }
            val key = ks.getKey(chosenAlias, password.toCharArray()) as PrivateKey
            val chain = ks.getCertificateChain(chosenAlias) ?: arrayOf(ks.getCertificate(chosenAlias))
            cleanKs.setKeyEntry(chosenAlias, key, password.toCharArray(), chain)
            cleanKs.store(out, password.toCharArray())
        }.toByteArray()

        val secretKey = getOrCreateAesKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(normalizedBytes)
        val encrypted = ByteArrayOutputStream().apply {
            write(iv.size)
            write(iv)
            write(ciphertext)
        }.toByteArray()
        writeBytesAtomically(encryptedReleaseKsFile, encrypted)
        return aliases
    }

    fun loadEncryptedReleaseSigningMaterial(password: String, alias: String?): SigningMaterial {
        require(encryptedReleaseKsFile.exists()) { "No release keystore configured. Generate or import a .p12 key first." }
        require(password.isNotBlank()) { "Enter your release keystore password before building." }
        val raw = encryptedReleaseKsFile.readBytes()
        require(raw.size > 16) { "Stored release keystore is corrupted. Please reset and re-import it." }
        val ivLen = raw[0].toInt() and 0xFF
        require(ivLen in 8..32 && 1 + ivLen < raw.size) { "Stored release keystore header is corrupted. Please reset and re-import it." }
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val ciphertext = raw.copyOfRange(1 + ivLen, raw.size)

        val p12Bytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            throw IllegalStateException("Release keystore encryption key changed or file is corrupted. Please reset and re-import your key.", e)
        }
        return loadP12(p12Bytes, password, alias, isDebug = false)
    }

    fun signApk(
        alignedInputApk: File,
        signedOutputApk: File,
        material: SigningMaterial,
    ) {
        val signerConfig = ApkSigner.SignerConfig.Builder(
            if (material.isDebug) "TOOLZ_DEBUG" else "TOOLZ_RELEASE",
            material.privateKey,
            material.certificates,
        ).build()

        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(alignedInputApk)
            .setOutputApk(signedOutputApk)
            .setCreatedBy("1.0 (Toolz Web-to-App)")
            .setMinSdkVersion(26)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()

        val verifyResult = ApkVerifier.Builder(signedOutputApk)
            .setMinCheckedPlatformVersion(26)
            .build()
            .verify()
        if (!verifyResult.isVerified) {
            val err = verifyResult.errors.joinToString("; ") { it.toString() }
            signedOutputApk.delete()
            error("Signed APK failed verification: $err")
        }
    }

    private fun loadKeyStoreWithFallback(bytes: ByteArray, password: String): KeyStore {
        val types = listOf("PKCS12", "BKS")
        var lastError: Throwable? = null
        for (type in types) {
            try {
                val ks = KeyStore.getInstance(type)
                ks.load(ByteArrayInputStream(bytes), password.toCharArray())
                return ks
            } catch (t: Throwable) {
                val msg = (t.message ?: "").lowercase()
                if (msg.contains("mac invalid") || msg.contains("wrong password") || t is UnrecoverableKeyException) {
                    throw IllegalArgumentException("Incorrect keystore password. Please check your password and try again.", t)
                }
                lastError = t
            }
        }
        throw IllegalArgumentException("Invalid or corrupted keystore file (expected .p12 / PKCS#12): ${lastError?.message}", lastError)
    }

    private fun writeBytesAtomically(dest: File, bytes: ByteArray) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        tmp.outputStream().use { it.write(bytes) }
        if (!tmp.renameTo(dest)) {
            dest.writeBytes(bytes)
            tmp.delete()
        }
    }

    private fun loadP12(
        p12Bytes: ByteArray,
        password: String,
        preferredAlias: String?,
        isDebug: Boolean,
    ): SigningMaterial {
        require(p12Bytes.isNotEmpty()) { "Keystore file is empty or corrupted" }
        val ks = loadKeyStoreWithFallback(p12Bytes, password)
        val targetAlias = preferredAlias?.takeIf { it.isNotBlank() }
            ?: ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
            ?: error("No key entry found in PKCS#12 keystore")
        val key = try {
            ks.getKey(targetAlias, password.toCharArray()) as? PrivateKey
                ?: error("Key '$targetAlias' is not a private key")
        } catch (e: UnrecoverableKeyException) {
            throw IllegalArgumentException("Incorrect password for key alias '$targetAlias'.", e)
        }
        val chain = ks.getCertificateChain(targetAlias)?.mapNotNull { it as? X509Certificate }
            ?: listOfNotNull(ks.getCertificate(targetAlias) as? X509Certificate)
        require(chain.isNotEmpty()) { "No X.509 certificate chain found for '$targetAlias'" }
        return SigningMaterial(key, chain, isDebug)
    }

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(AES_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                AES_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return keyGen.generateKey()
    }

    /**
     * Generates a minimal ASN.1 DER X.509 v3 self-signed certificate using pure
     * `java.security` (no BouncyCastle or `sun.security.*` required on Android).
     */
    private fun generateSelfSignedCert(keyPair: KeyPair, cn: String): X509Certificate {
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 25L * 365L * 86_400_000L)

        // OID 1.2.840.113549.1.1.11 (sha256WithRSAEncryption)
        val sigAlgId = derSeq(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00),
        )
        // CN=... (OID 2.5.4.3)
        val commonName = cn.removePrefix("CN=").substringBefore(",")
        val nameDer = derSeq(
            derSet(
                derSeq(
                    derOid(byteArrayOf(0x55, 0x04, 0x03)),
                    derUtf8String(commonName),
                ),
            ),
        )
        val validity = derSeq(derTime(notBefore), derTime(notAfter))
        val version = byteArrayOf(0xA0.toByte(), 0x03, 0x02, 0x01, 0x02) // v3
        val tbsCert = derSeq(
            version,
            derInteger(serial.toByteArray()),
            sigAlgId,
            nameDer,
            validity,
            nameDer,
            keyPair.public.encoded,
        )

        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(keyPair.private)
            update(tbsCert)
        }.sign()

        val certDer = derSeq(tbsCert, sigAlgId, derBitString(sig))
        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            else -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        items.forEach { baos.write(it) }
        return derTag(0x30, baos.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        items.forEach { baos.write(it) }
        return derTag(0x31, baos.toByteArray())
    }

    private fun derOid(bytes: ByteArray) = derTag(0x06, bytes)
    private fun derInteger(bytes: ByteArray) = derTag(0x02, bytes)
    private fun derUtf8String(s: String) = derTag(0x0C, s.toByteArray(Charsets.UTF_8))
    private fun derBitString(bytes: ByteArray) = derTag(0x03, byteArrayOf(0x00) + bytes)
    private fun derTime(date: Date): ByteArray {
        val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = date }
        val year = cal.get(java.util.Calendar.YEAR)
        return if (year in 1950..2049) {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
        } else {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTag(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
        }
    }
}
