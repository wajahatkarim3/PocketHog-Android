package com.wajahatkarim.pockethog

import com.wajahatkarim.pockethog.data.Account
import com.wajahatkarim.pockethog.data.Credential
import com.wajahatkarim.pockethog.data.OAuthTokens
import com.wajahatkarim.pockethog.data.PendingSignIn
import com.wajahatkarim.pockethog.data.PendingStore
import com.wajahatkarim.pockethog.data.SignInDenied
import com.wajahatkarim.pockethog.data.SignInExpired
import com.wajahatkarim.pockethog.data.SignInManager
import com.wajahatkarim.pockethog.data.SignInState
import com.wajahatkarim.pockethog.net.ApiRequest
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.OAuthClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SignInTest {
    private val server = MockWebServer()
    private val host get() = server.url("/").toString()
    private val store = object : PendingStore {
        var pending: PendingSignIn? = null
        override suspend fun loadPending() = pending
        override suspend fun savePending(pending: PendingSignIn?) { this.pending = pending }
    }

    @Before fun start() = server.start()
    @After fun stop() = server.shutdown()

    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    private fun manager(scope: CoroutineScope) = SignInManager(store, scope, { 1_000 }, account = { _, _ -> Account("a@example.com", null, emptyList()) })

    @Test
    fun `pkce challenge matches the example in rfc 7636`() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", OAuthClient.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test
    fun `a full sign-in proves it started here and asks only to read`() = runBlocking {
        answer("""{"client_id":"abc"}""", 201)
        answer("""{"access_token":"pha_1","refresh_token":"phr_1","expires_in":604800}""")
        val manager = manager(this)
        val page = manager.begin(host).toHttpUrl()
        assertTrue(page.queryParameter("scope")!!.split(" ").all { it.endsWith(":read") })
        assertEquals("S256", page.queryParameter("code_challenge_method"))
        assertTrue("client_name\":\"PocketHog" in server.takeRequest().body.readUtf8())

        manager.onRedirect(page.queryParameter("state"), "code1", null).join()
        val signedIn = manager.state.value as SignInState.SignedIn
        assertEquals(Credential.OAuth("abc", "pha_1", "phr_1", 604_801_000), signedIn.credential)
        val form = "http://x/?${server.takeRequest().body.readUtf8()}".toHttpUrl()
        assertEquals("code1", form.queryParameter("code"))
        assertEquals(OAuthClient.REDIRECT_URI, form.queryParameter("redirect_uri"))
        assertEquals(page.queryParameter("code_challenge"), OAuthClient.challenge(form.queryParameter("code_verifier")!!))
        assertNull("a redirect works once", store.pending)
    }

    @Test
    fun `a redirect from another app is ignored`() = runBlocking {
        answer("""{"client_id":"abc"}""", 201)
        val manager = manager(this)
        manager.begin(host)
        manager.onRedirect("guess", "stolen", null).join()
        manager.onRedirect(null, null, "access_denied").join()
        assertEquals(SignInState.Idle, manager.state.value)
        assertEquals("the real redirect can still arrive", "abc", store.pending?.clientId)
        assertEquals(1, server.requestCount)
        manager.onRedirect(store.pending!!.state, null, "access_denied").join()
        assertTrue((manager.state.value as SignInState.Failed).error is SignInDenied)
    }

    @Test
    fun `requests share one renewal`() = runBlocking {
        answer("""{"access_token":"new","expires_in":604800}""")
        val saved = mutableListOf<Credential.OAuth>()
        val tokens = OAuthTokens(Credential.OAuth("abc", "old", "phr_1", 1_000), OAuthClient(host), { 900 }) { saved += it }
        assertEquals(setOf("new"), List(5) { async { tokens.token() } }.awaitAll().toSet())
        assertEquals(1, server.requestCount)
        assertEquals("the refresh token stays when PostHog does not send a new one", "phr_1", saved.single().refreshToken)
    }

    @Test
    fun `a rejected token is renewed once and the request sent again`() = runBlocking {
        answer("{}", 401)
        answer("""{"access_token":"new","refresh_token":"phr_2","expires_in":604800}""")
        answer("""{"ok":true}""")
        val tokens = OAuthTokens(Credential.OAuth("abc", "old", "phr_1", Long.MAX_VALUE), OAuthClient(host)) {}
        assertEquals("""{"ok":true}""", HttpTransport(host, tokens).execute(ApiRequest("/api/users/@me/")))
        assertEquals(listOf("Bearer old", null, "Bearer new"), List(3) { server.takeRequest().getHeader("Authorization") })
    }

    @Test
    fun `offline keeps a token that still works and a revoked sign-in says so`() = runBlocking {
        answer("", 503)
        answer("""{"error":"invalid_grant"}""", 400)
        var clock = 900L
        val tokens = OAuthTokens(Credential.OAuth("abc", "old", "phr_1", 1_000), OAuthClient(host), { clock }) {}
        assertEquals("old", tokens.token())
        clock = 2_000
        assertTrue(runCatching { tokens.token() }.exceptionOrNull() is SignInExpired)
    }
}
