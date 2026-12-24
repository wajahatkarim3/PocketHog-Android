package com.wajahatkarim.pockethog

import android.app.Application
import com.wajahatkarim.pockethog.data.Credential
import com.wajahatkarim.pockethog.data.OAuthTokens
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.data.SessionStore
import com.wajahatkarim.pockethog.data.SignInManager
import com.wajahatkarim.pockethog.demo.DemoTransport
import com.wajahatkarim.pockethog.net.FixedToken
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.OAuthClient
import com.wajahatkarim.pockethog.net.ResponseCache
import com.wajahatkarim.pockethog.net.Transport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class PocketHogApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val sessionStore by lazy { SessionStore(this) }
    val responseCache by lazy { ResponseCache(File(cacheDir, "api")) }
    val signIn by lazy { SignInManager(sessionStore, scope) }
    // One instance, because its made-up times count back from the moment it is created.
    private val demo by lazy { DemoTransport() }
    private var oauthTokens: OAuthTokens? = null

    fun transport(session: Session): Transport = when (val credential = session.credential) {
        Credential.Demo -> demo
        is Credential.ApiKey -> HttpTransport(session.host, FixedToken(credential.value))
        is Credential.OAuth -> HttpTransport(session.host, tokens(session.host, credential))
    }

    /** One renewer per sign-in, whichever screen asks, so two never renew at once. */
    @Synchronized
    private fun tokens(host: String, credential: Credential.OAuth): OAuthTokens =
        oauthTokens?.takeIf { it.clientId == credential.clientId }
            ?: OAuthTokens(credential, OAuthClient(host), save = sessionStore::updateTokens).also { oauthTokens = it }

    fun repository(session: Session) =
        PostHogRepository(session, transport(session), responseCache.takeUnless { session.demo })

    suspend fun signOut(session: Session) {
        withContext(Dispatchers.IO) { responseCache.clear() }
        sessionStore.signOut()
        signIn.reset()
        val credential = session.credential as? Credential.OAuth ?: return
        // Ends the access in PostHog too. Signing out must also work offline, so nobody waits for this.
        scope.launch { withTimeoutOrNull(15_000) { runCatching { OAuthClient(session.host).revoke(credential) } } }
    }
}
