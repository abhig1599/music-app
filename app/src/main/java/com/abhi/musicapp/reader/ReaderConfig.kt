package com.abhi.musicapp.reader

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Which service reads documents aloud. */
enum class ReaderKind { GEMINI, CUSTOM }

/**
 * The one reader API the app holds (the Figma note: one API at a time; delete it and add another if it stops working).
 * Custom = any OpenAI-compatible service: [baseUrl] like https://api.openai.com/v1 and a speech [modelId].
 */
data class ReaderApi(
    val kind: ReaderKind,
    val name: String,
    val key: String,
    val baseUrl: String = "",
    val modelId: String = "",
    val enabled: Boolean = true,
) {
    /** "....hmwg": the last four characters only, as in the Figma field hint. */
    val keyHint: String get() = "...." + key.takeLast(4)
}

/**
 * Stores the reader API on the phone. The key is encrypted with an AES key that lives in the Android Keystore and
 * never leaves it; the rest is plain preferences. Nothing is sent anywhere except to the API the user entered.
 */
object ReaderConfig {
    private const val PREFS = "reader_config"
    private const val ALIAS = "music_app_reader_key"
    val current = mutableStateOf<ReaderApi?>(null)
    private var loaded = false

    fun load(ctx: Context): ReaderApi? {
        if (loaded) return current.value
        loaded = true
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = p.getString("api", null) ?: return null
        current.value = runCatching {
            val o = JSONObject(json)
            ReaderApi(
                ReaderKind.valueOf(o.getString("kind")), o.getString("name"), decrypt(o.getString("key")),
                o.optString("baseUrl"), o.optString("modelId"), o.optBoolean("enabled", true),
            )
        }.getOrNull()
        return current.value
    }

    fun save(ctx: Context, api: ReaderApi) {
        val o = JSONObject().put("kind", api.kind.name).put("name", api.name).put("key", encrypt(api.key))
            .put("baseUrl", api.baseUrl).put("modelId", api.modelId).put("enabled", api.enabled)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("api", o.toString()).apply()
        current.value = api; loaded = true
    }

    fun delete(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("api").apply()
        current.value = null; loaded = true
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, secretKey())
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(enc: String): String {
        val all = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, all, 0, 12))
        return String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
    }
}
