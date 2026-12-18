package com.priceraahi.app.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.priceraahi.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SettingsState(
    val serverUrl: String,
    val bubbleEnabled: Boolean,
    val quietStartHour: Int?,
    val quietEndHour: Int?,
    val onboarded: Boolean,
)

/** App settings. Plain preferences for non-secret values; the server token is encrypted with the Android Keystore. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("priceraahi_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state

    private fun read() = SettingsState(
        serverUrl = prefs.getString("server_url", null) ?: BuildConfig.DEFAULT_SERVER_URL,
        bubbleEnabled = prefs.getBoolean("bubble_enabled", false),
        quietStartHour = prefs.getInt("quiet_start", -1).takeIf { it >= 0 },
        quietEndHour = prefs.getInt("quiet_end", -1).takeIf { it >= 0 },
        onboarded = prefs.getBoolean("onboarded", false),
    )

    private fun edit(block: SharedPreferences.Editor.() -> Unit) { prefs.edit().apply(block).apply(); _state.value = read() }

    fun setServerUrl(url: String) = edit { putString("server_url", url.trim().trimEnd('/')); remove("token_enc") }
    fun setBubbleEnabled(v: Boolean) = edit { putBoolean("bubble_enabled", v) }
    fun setQuietHours(start: Int?, end: Int?) = edit { putInt("quiet_start", start ?: -1); putInt("quiet_end", end ?: -1) }
    fun setOnboarded() = edit { putBoolean("onboarded", true) }

    // Bubble position, in pixels from the right edge and the top.
    fun bubblePosition(defaultY: Int): Pair<Int, Int> = prefs.getInt("bubble_x", 0) to prefs.getInt("bubble_y", defaultY)
    fun saveBubblePosition(x: Int, y: Int) { prefs.edit().putInt("bubble_x", x).putInt("bubble_y", y).apply() }

    fun isQuietNow(hour: Int): Boolean {
        val s = state.value.quietStartHour ?: return false
        val e = state.value.quietEndHour ?: return false
        return if (s <= e) hour in s until e else hour >= s || hour < e
    }

    var token: String?
        get() = prefs.getString("token_enc", null)?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }
        set(v) { prefs.edit().apply { if (v == null) remove("token_enc") else putString("token_enc", Crypto.encrypt(v)) }.apply() }

    fun clearAll() { prefs.edit().clear().apply(); _state.value = read() }

    private object Crypto {
        private const val ALIAS = "priceraahi_token_key"
        private fun key(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            return gen.generateKey()
        }
        fun encrypt(plain: String): String {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            val out = c.iv + c.doFinal(plain.toByteArray())
            return Base64.encodeToString(out, Base64.NO_WRAP)
        }
        fun decrypt(enc: String): String {
            val raw = Base64.decode(enc, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12))) }
            return String(c.doFinal(raw.copyOfRange(12, raw.size)))
        }
    }
}
