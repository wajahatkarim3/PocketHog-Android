package com.wajahatkarim.pockethog.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Session(
    val host: String,
    val apiKey: String,
    val projectId: Long,
    val projectName: String,
    val userEmail: String,
    val demo: Boolean = false,
) {
    val webUrl: String get() = "${host.trimEnd('/')}/project/$projectId"

    // Keeps the key out of logs and crash reports.
    override fun toString() = "Session(host=$host, projectId=$projectId, demo=$demo)"
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

private val Context.dataStore by preferencesDataStore("pockethog")

class SessionStore(private val context: Context) {
    private object Keys {
        val host = stringPreferencesKey("host")
        val apiKey = stringPreferencesKey("api_key_encrypted")
        val projectId = longPreferencesKey("project_id")
        val projectName = stringPreferencesKey("project_name")
        val email = stringPreferencesKey("email")
        val demo = booleanPreferencesKey("demo")
        val theme = stringPreferencesKey("theme")
    }

    val session: Flow<Session?> = context.dataStore.data.map { prefs ->
        val projectId = prefs[Keys.projectId] ?: return@map null
        val demo = prefs[Keys.demo] ?: false
        // A key that no longer decrypts (for example after a device restore) means signing in again.
        val apiKey = if (demo) "" else prefs[Keys.apiKey]?.let(KeyVault::decrypt) ?: return@map null
        Session(
            host = prefs[Keys.host].orEmpty(),
            apiKey = apiKey,
            projectId = projectId,
            projectName = prefs[Keys.projectName].orEmpty(),
            userEmail = prefs[Keys.email].orEmpty(),
            demo = demo,
        )
    }.distinctUntilChanged()

    val theme: Flow<ThemeMode> = context.dataStore.data
        .map { prefs -> ThemeMode.entries.find { it.name == prefs[Keys.theme] } ?: ThemeMode.SYSTEM }
        .distinctUntilChanged()

    suspend fun save(session: Session) {
        val encrypted = if (session.demo) null else KeyVault.encrypt(session.apiKey)
        context.dataStore.edit { prefs ->
            prefs[Keys.host] = session.host
            if (encrypted == null) prefs.remove(Keys.apiKey) else prefs[Keys.apiKey] = encrypted
            prefs[Keys.projectId] = session.projectId
            prefs[Keys.projectName] = session.projectName
            prefs[Keys.email] = session.userEmail
            prefs[Keys.demo] = session.demo
        }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.theme] = mode.name }
    }

    suspend fun signOut() {
        context.dataStore.edit { prefs ->
            val theme = prefs[Keys.theme]
            prefs.clear()
            theme?.let { prefs[Keys.theme] = it }
        }
    }
}

/** Encrypts the PostHog key with an AES key that never leaves the Android Keystore. */
private object KeyVault {
    private const val ALIAS = "pockethog_api_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String? = runCatching {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        }
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()

    @Synchronized
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }
}
