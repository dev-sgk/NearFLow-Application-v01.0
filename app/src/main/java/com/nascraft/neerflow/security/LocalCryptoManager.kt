package com.nascraft.neerflow.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CryptoCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherPayload: String): String
}

/**
 * Pure JCA AES-256-GCM framing ("v1:" + Base64(12B IV || ciphertext + 128b tag))
 * shared between AndroidKeystoreCryptoManager and JVM unit tests.
 */
object AesGcmCodec {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val VERSION_PREFIX = "v1:"
    private val secureRandom = SecureRandom()

    fun encryptWithKey(key: SecretKey, plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return VERSION_PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    fun decryptWithKey(key: SecretKey, payload: String): String {
        require(payload.startsWith(VERSION_PREFIX)) { "Unsupported ciphertext prefix" }
        val combined = Base64.getDecoder().decode(payload.removePrefix(VERSION_PREFIX))
        require(combined.size > IV_BYTES) { "Malformed ciphertext payload" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val encrypted = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    fun generateRandomPassphraseBytes(size: Int = 32): ByteArray {
        val bytes = ByteArray(size)
        secureRandom.nextBytes(bytes)
        return bytes
    }
}

@Suppress("DEPRECATION")
class AndroidKeystoreCryptoManager(context: Context) : CryptoCipher {

    private val appContext = context.applicationContext

    private val masterKey = MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val secretPrefs: SharedPreferences = EncryptedSharedPreferences.create(
        appContext,
        "nearflow_keystore_secrets",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun getOrCreateKeystoreSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    override fun encrypt(plainText: String): String {
        val key = getOrCreateKeystoreSecretKey()
        return AesGcmCodec.encryptWithKey(key, plainText)
    }

    override fun decrypt(cipherPayload: String): String {
        if (!cipherPayload.startsWith("v1:")) {
            throw GeneralSecurityException("Unencrypted or invalid cache payload")
        }
        val key = getOrCreateKeystoreSecretKey()
        return AesGcmCodec.decryptWithKey(key, cipherPayload)
    }

    fun getOrCreateDbPassphrase(onPassphraseRotated: (() -> Unit)? = null): ByteArray {
        val existingSealed = secretPrefs.getString(KEY_DB_PASSPHRASE, null)
        if (!existingSealed.isNullOrBlank()) {
            val decodedB64 = runCatching { decrypt(existingSealed) }.getOrNull()
            if (!decodedB64.isNullOrBlank()) {
                return Base64.getDecoder().decode(decodedB64)
            }
        }
        onPassphraseRotated?.invoke()
        val raw = AesGcmCodec.generateRandomPassphraseBytes(32)
        val b64 = Base64.getEncoder().encodeToString(raw)
        secretPrefs.edit().putString(KEY_DB_PASSPHRASE, encrypt(b64)).commit()
        return raw
    }

    fun wipeCryptoState() {
        secretPrefs.edit().clear().commit()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "nearflow_pii_aes256_gcm_v1"
        const val KEY_DB_PASSPHRASE = "sqlcipher_db_passphrase"
    }
}
