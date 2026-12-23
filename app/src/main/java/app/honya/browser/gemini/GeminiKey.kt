package app.honya.browser.gemini

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.honya.browser.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The key in use. [isOwn] is false for the one built into the app from local.properties. */
data class ApiKey(val value: String, val isOwn: Boolean) {
    // Keeps the key out of logs.
    override fun toString() = "ApiKey(${ending}, own=$isOwn)"
    val ending get() = "…" + value.takeLast(4)
}

/** Stores the reader's own Gemini key, encrypted with a key that never leaves Android's key store. */
class GeminiKey(context: Context) {
    private val saved = context.getSharedPreferences("gemini", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())

    /** Null when there is no key at all. */
    val state = _state.asStateFlow()

    fun save(value: String) {
        val cipher = Cipher.getInstance(METHOD).apply { init(Cipher.ENCRYPT_MODE, lock()) }
        val hidden = cipher.iv + cipher.doFinal(value.toByteArray())
        saved.edit().putString(NAME, Base64.encodeToString(hidden, Base64.NO_WRAP)).apply()
        _state.value = ApiKey(value, isOwn = true)
    }

    /** Goes back to the built-in key. */
    fun clear() {
        saved.edit().remove(NAME).apply()
        _state.value = builtIn()
    }

    private fun load(): ApiKey? {
        val hidden = saved.getString(NAME, null) ?: return builtIn()
        return runCatching {
            val bytes = Base64.decode(hidden, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(METHOD)
            cipher.init(Cipher.DECRYPT_MODE, lock(), GCMParameterSpec(128, bytes, 0, IV))
            ApiKey(cipher.doFinal(bytes, IV, bytes.size - IV).decodeToString(), isOwn = true)
        }.getOrElse { builtIn() }
    }

    private fun builtIn() = BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() }?.let { ApiKey(it, isOwn = false) }

    private fun lock(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private companion object {
        const val NAME = "gemini_api_key"
        const val METHOD = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
