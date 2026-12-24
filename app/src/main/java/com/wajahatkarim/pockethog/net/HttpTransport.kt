package com.wajahatkarim.pockethog.net

import com.wajahatkarim.pockethog.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

class ApiException(val status: Int, val detail: String?, val retryAfterSeconds: Int? = null) :
    IOException(detail ?: "PostHog answered with status $status") {

    /** The scope the key lacks, such as `query:read`. PostHog names it in the 403 detail. */
    val missingScope: String? =
        if (status == 403) MISSING_SCOPE.find(detail.orEmpty())?.groupValues?.get(1) else null

    private companion object {
        val MISSING_SCOPE = Regex("missing required scope '([^']+)'")
    }
}

class HttpTransport(
    private val host: String,
    private val tokens: TokenSource,
    private val client: OkHttpClient = sharedClient,
) : Transport {

    // PostHog limits how many queries one key can run at once. Waiting here is cheaper than a 429.
    private val slots = Semaphore(3)

    override suspend fun execute(request: ApiRequest): String {
        ReadOnlyPolicy.check(request)
        val url = (host.trimEnd('/') + request.path).toHttpUrl().newBuilder().apply {
            request.query.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()
        val token = tokens.token()
        return try {
            send(request, url, token)
        } catch (error: ApiException) {
            if (error.status != 401) throw error
            // The token can end early, for example when PostHog ends a session. Try once with a new one.
            send(request, url, tokens.renew(token) ?: throw error)
        }
    }

    private suspend fun send(request: ApiRequest, url: HttpUrl, token: String): String {
        val call = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .header("User-Agent", "PocketHog-Android/${BuildConfig.VERSION_NAME}")
            .apply { request.body?.let { post(it.toString().toRequestBody(JSON)) } }
            .build()
        return slots.withPermit {
            withContext(Dispatchers.IO) {
                client.newCall(call).await().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw response.toException(text)
                    text
                }
            }
        }
    }

    private fun Response.toException(text: String): ApiException {
        val body = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        return ApiException(code, body.str("detail") ?: body.str("error"), header("Retry-After")?.toIntOrNull())
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(75, TimeUnit.SECONDS)
                .build()
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, _, _ -> response.close() }
        }
    })
}
