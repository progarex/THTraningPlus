package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TokenCipher(private val key: () -> SecretKey) {
    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)))
    }

    fun decrypt(value: String): String {
        val bytes = Base64.getDecoder().decode(value)
        require(bytes.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }
}

class EncryptedAccountTokenStore(context: Context) : AccountTokenStore {
    private val preferences = context.getSharedPreferences("online-session", Context.MODE_PRIVATE)
    private val cipher =
        TokenCipher {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (keyStore.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true).build(),
                )
            }.generateKey()
        }

    override fun read(): PasswordAccount? =
        try {
            preferences.getString("ciphertext", null)?.let { encrypted ->
                val value = Json.parseToJsonElement(cipher.decrypt(encrypted)).jsonObject

                fun text(name: String) = value.getValue(name).jsonPrimitive.content
                PasswordAccount(text("access"), text("id"), text("username"), text("expiry").toLong(), text("refresh"))
            }
        } catch (_: Exception) {
            preferences.edit().clear().commit()
            null
        }

    override fun write(account: PasswordAccount?) {
        val encrypted =
            account?.let {
                cipher.encrypt(
                    buildJsonObject {
                        put("access", JsonPrimitive(it.bearer().removePrefix("Bearer ")))
                        put("refresh", JsonPrimitive(it.refreshToken))
                        put("id", JsonPrimitive(it.userId))
                        put("username", JsonPrimitive(it.username))
                        put("expiry", JsonPrimitive(it.expiresAt))
                    }.toString(),
                )
            }
        check(preferences.edit().clear().apply { if (encrypted != null) putString("ciphertext", encrypted) }.commit())
    }

    companion object {
        private const val ALIAS = "opentraining.account.v1"
    }
}

object OnlineAccounts {
    @Volatile private var instance: PasswordAccountClient? = null

    @Synchronized fun client(context: Context): PasswordAccountClient =
        instance ?: PasswordAccountClient(
            PasswordAccountTransport(), EncryptedAccountTokenStore(context.applicationContext),
        ).also { instance = it }
}
