package app.caloriecount.settings

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface ApiKeyStore {
    fun get(): String?
    fun set(key: String)
    fun clear()
}

fun interface SecretKeyProvider {
    fun key(): SecretKey
}

/** Name of the SharedPreferences file holding the encrypted key (excluded from backups). */
const val SECURE_PREFS_NAME = "secure_prefs"

class KeystoreApiKeyStore(
    private val prefs: SharedPreferences,
    private val keys: SecretKeyProvider,
) : ApiKeyStore {

    override fun get(): String? {
        val stored = prefs.getString(PREF_KEY, null) ?: return null
        return try {
            val (iv, ct) = stored.split(":", limit = 2).map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            null // unreadable (e.g. key lost after restore); treat as not set
        }
    }

    override fun set(key: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.key())
        val ct = cipher.doFinal(key.toByteArray(Charsets.UTF_8))
        val value = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ct, Base64.NO_WRAP)
        prefs.edit().putString(PREF_KEY, value).apply()
    }

    override fun clear() {
        prefs.edit().remove(PREF_KEY).apply()
    }

    companion object {
        const val PREF_KEY = "api_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}

class AndroidKeystoreKeyProvider : SecretKeyProvider {
    override fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "anthropic_api_key_v1"
    }
}
