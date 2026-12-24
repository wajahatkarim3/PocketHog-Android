package com.wajahatkarim.pockethog.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One call to the PostHog API. A request with a [body] is a POST, everything else is a GET. */
data class ApiRequest(
    val path: String,
    val query: Map<String, String> = emptyMap(),
    val body: JsonObject? = null,
)

fun interface Transport {
    suspend fun execute(request: ApiRequest): String
}

class ReadOnlyViolation(message: String) : IllegalStateException(message)

/**
 * PocketHog never changes anything in PostHog. PostHog runs its queries over POST, so those few endpoints are listed
 * here by hand, and every other POST is refused before it leaves the phone.
 */
object ReadOnlyPolicy {
    private val readOnlyPosts = listOf(
        Regex("^/api/projects/\\d+/query/$"),
        Regex("^/api/projects/\\d+/error_tracking/query/(issues|issue|issue_events)/$"),
    )
    private val queryKinds = setOf("HogQLQuery", "WebOverviewQuery", "WebStatsTableQuery")

    fun check(request: ApiRequest) {
        if (!request.path.startsWith("/api/")) throw ReadOnlyViolation("Not an API path: ${request.path}")
        val body = request.body ?: return
        if (readOnlyPosts.none { it.matches(request.path) }) {
            throw ReadOnlyViolation("PocketHog is read-only, POST ${request.path} is not allowed")
        }
        if (request.path.endsWith("/query/")) {
            val kind = (body["query"] as? JsonObject)?.get("kind")?.jsonPrimitive?.content
            if (kind !in queryKinds) throw ReadOnlyViolation("Query kind $kind is not allowed")
        }
    }
}
