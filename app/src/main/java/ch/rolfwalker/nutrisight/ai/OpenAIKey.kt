package ch.rolfwalker.nutrisight.ai

import android.content.Context
import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import ch.rolfwalker.nutrisight.NutriSightApp

/** The OpenAI API key (Keychain on iOS): AES/GCM with a key in the Android Keystore, ciphertext in private prefs. Never logged. */
object OpenAIKey {
    private const val ALIAS = "ch.rolfwalker.nutrisight.openai"
    private const val PREFS = "openai_secure"
    private const val CT = "apiKey.ct"
    private const val IV = "apiKey.iv"

    private val prefs get() = NutriSightApp.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Bumped on every save so composables reading [hasKey] update. */
    private val revision = androidx.compose.runtime.mutableIntStateOf(0)

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun load(): String? = runCatching {
        val ct = prefs.getString(CT, null) ?: return null
        val iv = prefs.getString(IV, null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    /** Saves the trimmed key; an empty key deletes it. */
    fun save(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(CT).remove(IV).apply()
            revision.intValue++
            return
        }
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val ct = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                .putString(IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .apply()
        }
        revision.intValue++
    }

    /** Cheap check (no decryption): a key is only stored when it is not empty. */
    val hasKey: Boolean get() = revision.intValue >= 0 && prefs.contains(CT)
}
