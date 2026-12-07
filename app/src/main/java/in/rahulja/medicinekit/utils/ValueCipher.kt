package `in`.rahulja.medicinekit.utils

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One-time plaintext → AES/GCM ciphertext migration using a keystore-backed key.
 * After migration, raw SharedPreferences are never written for protected keys.
 */
class ValueCipher private constructor(
    private val context: Context
) {

    companion object {
        @Volatile
        private var INSTANCE: ValueCipher? = null

        private const val MASTER_KEY_ALIAS = "value_cipher_key"

        fun getInstance(context: Context): ValueCipher = INSTANCE ?: synchronized(this) {
            INSTANCE ?: ValueCipher(context.applicationContext).also { INSTANCE = it }
        }
    }

    private suspend fun ensureKeyExists() = withContext(Dispatchers.IO) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(MASTER_KEY_ALIAS)) {
            val spec = KeyGenParameterSpec.Builder(MASTER_KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            KeyStore.getInstance("AndroidKeyStore").run {
                load(null)
                if (!containsAlias(MASTER_KEY_ALIAS)) {
                    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                    keyGenerator.init(spec)
                    keyGenerator.generateKey()
                }
            }
        }
    }

    init {
        runBlocking { ensureKeyExists() }
    }

    private suspend fun getSecretKey(): SecretKey = withContext(Dispatchers.IO) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.getKey(MASTER_KEY_ALIAS, null) as SecretKey
    }

    suspend fun encrypt(plaintext: String): String = withContext(Dispatchers.IO) {
        val key = getSecretKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray())
        // prepend IV (12 bytes) + ciphertext
        Base64.encodeToString(iv + ciphertext, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    suspend fun decrypt(ciphertextB64: String): String = withContext(Dispatchers.IO) {
        val key = getSecretKey()
        val data = Base64.decode(ciphertextB64, Base64.NO_WRAP or Base64.NO_PADDING)
        val iv = data.copyOfRange(0, 12)
        val ciphertext = data.copyOfRange(12, data.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext))
    }
}