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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed interface Credential {
    data class ApiKey(val value: String) : Credential {
        override fun toString() = "ApiKey"
    }

    @Serializable
    data class OAuth(val clientId: String, val accessToken: String, val refreshToken: String?, val expiresAt: Long) : Credential {
        override fun toString() = "OAuth"
    }

    data object Demo : Credential
}

data class Session(
    val host: String,
    val credential: Credential,
    val projectId: Long,
    val projectName: String,
    val userEmail: String,
) {
    val demo: Boolean get() = credential == Credential.Demo
    val webUrl: String get() = "${host.trimEnd('/')}/project/$projectId"

}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

private val Context.dataStore by preferencesDataStore("pockethog")

class SessionStore(private val context: Context) : PendingStore {
    private object Keys {
        val host = stringPreferencesKey("host")
        val apiKey = stringPreferencesKey("api_key_encrypted")
        val oauth = stringPreferencesKey("oauth_encrypted")
        val pending = stringPreferencesKey("pending_sign_in_encrypted")
        val projectId = longPreferencesKey("project_id")
        val projectName = stringPreferencesKey("project_name")
        val email = stringPreferencesKey("email")
        val demo = booleanPreferencesKey("demo")
        val theme = stringPreferencesKey("theme")
    }

    val session: Flow<Session?> = context.dataStore.data.map { prefs ->
        val projectId = prefs[Keys.projectId] ?: return@map null
        // A credential that no longer decrypts (for example after a device restore) means signing in again.
        val credential = when {
            prefs[Keys.demo] == true -> Credential.Demo
            else -> prefs[Keys.oauth]?.let { KeyVault.open<Credential.OAuth>(it) }
                ?: prefs[Keys.apiKey]?.let(KeyVault::decrypt)?.let(Credential::ApiKey)
                ?: return@map null
        }
        Session(
            host = prefs[Keys.host].orEmpty(),
            credential = credential,
            projectId = projectId,
            projectName = prefs[Keys.projectName].orEmpty(),
            userEmail = prefs[Keys.email].orEmpty(),
        )
    }.distinctUntilChanged()

    val theme: Flow<ThemeMode> = context.dataStore.data
        .map { prefs -> ThemeMode.entries.find { it.name == prefs[Keys.theme] } ?: ThemeMode.SYSTEM }
        .distinctUntilChanged()

    suspend fun save(session: Session) {
        val apiKey = (session.credential as? Credential.ApiKey)?.let { KeyVault.encrypt(it.value) }
        val oauth = (session.credential as? Credential.OAuth)?.let { KeyVault.seal(it) }
        context.dataStore.edit { prefs ->
            prefs[Keys.host] = session.host
            if (apiKey == null) prefs.remove(Keys.apiKey) else prefs[Keys.apiKey] = apiKey
            if (oauth == null) prefs.remove(Keys.oauth) else prefs[Keys.oauth] = oauth
            prefs.remove(Keys.pending)
            prefs[Keys.projectId] = session.projectId
            prefs[Keys.projectName] = session.projectName
            prefs[Keys.email] = session.userEmail
            prefs[Keys.demo] = session.demo
        }
    }

    suspend fun setProject(project: Project) {
        context.dataStore.edit { prefs ->
            prefs[Keys.projectId] = project.id
            prefs[Keys.projectName] = project.name
        }
    }

    /** Stores renewed tokens, unless the person signed out or signed in again in the meantime. */
    suspend fun updateTokens(credential: Credential.OAuth) {
        val sealed = KeyVault.seal(credential)
        context.dataStore.edit { prefs ->
            val stored = prefs[Keys.oauth]?.let { KeyVault.open<Credential.OAuth>(it) }
            if (stored?.clientId == credential.clientId) prefs[Keys.oauth] = sealed
        }
    }

    override suspend fun loadPending(): PendingSignIn? =
        context.dataStore.data.first()[Keys.pending]?.let { KeyVault.open<PendingSignIn>(it) }

    override suspend fun savePending(pending: PendingSignIn?) {
        val sealed = pending?.let { KeyVault.seal(it) }
        context.dataStore.edit { prefs -> if (sealed == null) prefs.remove(Keys.pending) else prefs[Keys.pending] = sealed }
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

/** Encrypts keys and tokens with an AES key that never leaves the Android Keystore. */
private object KeyVault {
    private const val ALIAS = "pockethog_api_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    inline fun <reified T> seal(value: T): String = encrypt(Json.encodeToString(value))

    inline fun <reified T> open(encoded: String): T? =
        decrypt(encoded)?.let { runCatching { Json.decodeFromString<T>(it) }.getOrNull() }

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
