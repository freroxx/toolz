package com.frerox.toolz.util.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Direct AndroidKeyStore AES-256-GCM wrapping for stored passphrase strings.
 *
 * Replaces EncryptedSharedPreferences/MasterKey, whose entire API surface was
 * deprecated in security-crypto 1.1.0. Storage stays in ordinary (plaintext)
 * SharedPreferences, but values are ciphertext only: Base64(iv || ct) with an
 * "v2:" prefix so readers can tell formats apart. Key material never leaves
 * the Keystore.
 */
object VaultKeyWrapper {

    private const val KEY_ALIAS = "toolz_vault_wrap_v2"
    private const val PREFIX = "v2:"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(KeyProperties.KEY_ALGORITHM_AES + "/" +
            KeyProperties.BLOCK_MODE_GCM + "/" + KeyProperties.ENCRYPTION_PADDING_NONE)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ct = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(cipher.iv.size + ct.size)
        System.arraycopy(cipher.iv, 0, combined, 0, cipher.iv.size)
        System.arraycopy(ct, 0, combined, cipher.iv.size, ct.size)
        return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /** @throws IllegalStateException when the value is not valid v2 ciphertext. */
    fun decrypt(encoded: String): String {
        require(encoded.startsWith(PREFIX)) { "Not a v2 wrapped value" }
        val combined = try {
            Base64.decode(encoded.removePrefix(PREFIX), Base64.NO_WRAP)
        } catch (e: Exception) {
            throw IllegalStateException("v2 value is not valid Base64", e)
        }
        require(combined.size > IV_BYTES) { "v2 value too short" }
        val cipher = Cipher.getInstance(KeyProperties.KEY_ALGORITHM_AES + "/" +
            KeyProperties.BLOCK_MODE_GCM + "/" + KeyProperties.ENCRYPTION_PADDING_NONE)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(GCM_TAG_BITS, combined.copyOfRange(0, IV_BYTES))
        )
        return try {
            String(
                cipher.doFinal(combined.copyOfRange(IV_BYTES, combined.size)),
                StandardCharsets.UTF_8
            )
        } catch (e: Exception) {
            throw IllegalStateException("v2 decryption failed", e)
        }
    }

    fun isWrapped(value: String?): Boolean = value?.startsWith(PREFIX) == true

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
