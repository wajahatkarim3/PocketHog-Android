package com.wajahatkarim.pockethog.net

import com.wajahatkarim.pockethog.BuildConfig
import com.wajahatkarim.pockethog.data.Credential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class OAuthException(val code: String, detail: String?) : IOException(detail ?: code)

/**
 * "Sign in with PostHog": OAuth with PKCE, without a server of our own. PocketHog registers itself with the PostHog
 * instance the person picked (RFC 7591), so the same code works on both clouds and on self-hosted servers.
 *
 * These calls only create and end the sign-in. Project data goes through [HttpTransport] and its read-only rule.
 */
class OAuthClient(private val host: String, private val client: OkHttpClient = HttpTransport.sharedClient) {

    suspend fun register(): String {
        val body = buildJsonObject {
            put("client_name", "PocketHog")
            putJsonArray("redirect_uris") { add(REDIRECT_URI) }
            putJsonArray("grant_types") { add("authorization_code"); add("refresh_token") }
            putJsonArray("response_types") { add("code") }
            put("token_endpoint_auth_method", "none")
            // PostHog never grants this registration more than what it lists here.
            put("scope", SCOPES.joinToString(" "))
        }
        val answer = post("/oauth/register/", body.toString().toRequestBody("application/json".toMediaType()))
        return answer.str("client_id") ?: throw OAuthException("no_client_id", null)
    }

    fun authorizeUrl(clientId: String, verifier: String, state: String): String =
        "${host.trimEnd('/')}/oauth/authorize/".toHttpUrl().newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("redirect_uri", REDIRECT_URI)
            .addQueryParameter("scope", SCOPES.joinToString(" "))
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", challenge(verifier))
            .addQueryParameter("code_challenge_method", "S256")
            .build().toString()

    suspend fun exchange(clientId: String, code: String, verifier: String, now: Long): Credential.OAuth = tokens(
        FormBody.Builder().add("grant_type", "authorization_code").add("client_id", clientId).add("code", code)
            .add("redirect_uri", REDIRECT_URI).add("code_verifier", verifier).build(),
        clientId, null, now,
    )

    suspend fun refresh(old: Credential.OAuth, now: Long): Credential.OAuth = tokens(
        FormBody.Builder().add("grant_type", "refresh_token").add("client_id", old.clientId)
            .add("refresh_token", old.refreshToken ?: throw OAuthException("invalid_grant", null)).build(),
        old.clientId, old.refreshToken, now,
    )

    suspend fun revoke(credential: Credential.OAuth) {
        val token = credential.refreshToken ?: credential.accessToken
        post("/oauth/revoke/", FormBody.Builder().add("client_id", credential.clientId).add("token", token).build())
    }

    private suspend fun tokens(form: FormBody, clientId: String, oldRefresh: String?, now: Long): Credential.OAuth {
        val answer = post("/oauth/token/", form)
        return Credential.OAuth(
            clientId = clientId,
            accessToken = answer.str("access_token") ?: throw OAuthException("no_token", null),
            // PostHog may keep the same refresh token and not repeat it.
            refreshToken = answer.str("refresh_token") ?: oldRefresh,
            expiresAt = now + (answer.num("expires_in")?.toLong() ?: 3600L) * 1000,
        )
    }

    private suspend fun post(path: String, body: RequestBody): JsonElement? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(host.trimEnd('/') + path).post(body)
            .header("Accept", "application/json")
            .header("User-Agent", "PocketHog-Android/${BuildConfig.VERSION_NAME}")
            .build()
        client.newCall(request).await().use { response ->
            val json = runCatching { Json.parseToJsonElement(response.body?.string().orEmpty()) }.getOrNull()
            if (!response.isSuccessful) {
                throw OAuthException(json.str("error") ?: "http_${response.code}", json.str("error_description"))
            }
            json
        }
    }

    companion object {
        const val REDIRECT_URI = "com.wajahatkarim.pockethog:/oauth"

        /** The least every screen needs. All of them only read. */
        val SCOPES = listOf(
            "user:read", "organization:read", "project:read", "query:read", "insight:read", "dashboard:read",
            "session_recording:read", "error_tracking:read", "person:read", "feature_flag:read",
        )

        private val urlSafe = Base64.getUrlEncoder().withoutPadding()

        fun randomToken(): String = urlSafe.encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))

        fun challenge(verifier: String): String =
            urlSafe.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
    }
}
