package com.wajahatkarim.pockethog

import com.wajahatkarim.pockethog.net.ApiException
import com.wajahatkarim.pockethog.net.ApiRequest
import com.wajahatkarim.pockethog.net.FixedToken
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.ReadOnlyPolicy
import com.wajahatkarim.pockethog.net.ReadOnlyViolation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReadOnlyPolicyTest {
    private fun query(kind: String) = buildJsonObject { putJsonObject("query") { put("kind", kind) } }

    @Test
    fun `reads are allowed`() {
        ReadOnlyPolicy.check(ApiRequest("/api/projects/1/dashboards/"))
        ReadOnlyPolicy.check(ApiRequest("/api/projects/1/query/", body = query("HogQLQuery")))
        ReadOnlyPolicy.check(ApiRequest("/api/projects/1/error_tracking/query/issues/", body = buildJsonObject {}))
    }

    @Test
    fun `any other post is refused`() {
        listOf("dashboards/", "feature_flags/1/", "insights/viewed/", "query/../persons/", "error_tracking/issues/a/assign/").forEach { path ->
            assertThrows(path, ReadOnlyViolation::class.java) {
                ReadOnlyPolicy.check(ApiRequest("/api/projects/1/$path", body = buildJsonObject {}))
            }
        }
        assertThrows(ReadOnlyViolation::class.java) { ReadOnlyPolicy.check(ApiRequest("/api/projects/1/query/", body = query("SomethingElse"))) }
    }

    @Test
    fun `a refused request never reaches the server`() = runTest {
        MockWebServer().use { server ->
            server.start()
            val transport = HttpTransport(server.url("/").toString(), FixedToken("phx_test"))
            val result = runCatching { transport.execute(ApiRequest("/api/projects/1/dashboards/", body = buildJsonObject {})) }
            assertEquals(ReadOnlyViolation::class, result.exceptionOrNull()!!::class)
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `requests carry the key and errors name the missing scope`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403).setBody("""{"detail":"API key missing required scope 'person:read'"}"""))
            server.start()
            val transport = HttpTransport(server.url("/").toString(), FixedToken("phx_test"))
            val error = runCatching { transport.execute(ApiRequest("/api/projects/1/persons/", mapOf("search" to "a&b"))) }.exceptionOrNull() as ApiException
            assertEquals("person:read", error.missingScope)
            val sent = server.takeRequest()
            assertEquals("Bearer phx_test", sent.getHeader("Authorization"))
            assertEquals("/api/projects/1/persons/?search=a%26b", sent.path)
        }
    }
}
