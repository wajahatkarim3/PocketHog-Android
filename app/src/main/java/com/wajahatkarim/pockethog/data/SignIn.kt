package com.wajahatkarim.pockethog.data

import com.wajahatkarim.pockethog.net.FixedToken
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.OAuthClient
import com.wajahatkarim.pockethog.net.OAuthException
import com.wajahatkarim.pockethog.net.TokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException

/** What has to survive while the person is in the browser. Android may close the app in that time. */
@Serializable
data class PendingSignIn(val host: String, val clientId: String, val verifier: String, val state: String, val startedAt: Long)

interface PendingStore {
    suspend fun loadPending(): PendingSignIn?
    suspend fun savePending(pending: PendingSignIn?)
}

sealed interface SignInState {
    data object Idle : SignInState
    data object Finishing : SignInState
    data class SignedIn(val host: String, val credential: Credential.OAuth, val account: Account) : SignInState
    data class Failed(val error: Throwable) : SignInState
}

class SignInDenied : Exception()

class SignInManager(
    private val store: PendingStore,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val oauth: (host: String) -> OAuthClient = { OAuthClient(it) },
    private val account: suspend (host: String, token: TokenSource) -> Account = { host, token -> PostHogRepository.account(HttpTransport(host, token)) },
) {
    private val mutable = MutableStateFlow<SignInState>(SignInState.Idle)
    val state: StateFlow<SignInState> = mutable.asStateFlow()
    private val redirects = Mutex()

    /** Prepares a sign-in and returns the page to open in the browser. */
    suspend fun begin(host: String): String {
        mutable.value = SignInState.Idle
        val client = oauth(host)
        val pending = PendingSignIn(host, client.register(), OAuthClient.randomToken(), OAuthClient.randomToken(), now())
        store.savePending(pending)
        return client.authorizeUrl(pending.clientId, pending.verifier, pending.state)
    }

    fun onRedirect(state: String?, code: String?, error: String?) = scope.launch {
        redirects.withLock {
            val pending = store.loadPending() ?: return@withLock
            // Any app can open our link. Only the browser that we sent out knows the state, so ignore the rest.
            if (state != pending.state || now() - pending.startedAt > MAX_AGE_MS) return@withLock
            store.savePending(null)
            if (code == null) {
                mutable.value = SignInState.Failed(if (error == "access_denied") SignInDenied() else OAuthException(error ?: "no_code", null))
                return@withLock
            }
            mutable.value = SignInState.Finishing
            mutable.value = try {
                val credential = oauth(pending.host).exchange(pending.clientId, code, pending.verifier, now())
                SignInState.SignedIn(pending.host, credential, account(pending.host, FixedToken(credential.accessToken)))
            } catch (failure: Exception) {
                SignInState.Failed(failure)
            }
        }
    }

    fun reset() {
        mutable.value = SignInState.Idle
    }

    private companion object {
        const val MAX_AGE_MS = 60 * 60 * 1000L
    }
}

/** PostHog ended the sign-in: it was revoked, or the app was not opened for a month. */
class SignInExpired : IOException()

/** Renews the access token shortly before it runs out. Requests that need it at the same time share one renewal. */
class OAuthTokens(
    private var current: Credential.OAuth,
    private val client: OAuthClient,
    private val now: () -> Long = System::currentTimeMillis,
    private val save: suspend (Credential.OAuth) -> Unit,
) : TokenSource {
    private val lock = Mutex()

    val clientId: String = current.clientId

    override suspend fun token(): String = lock.withLock {
        if (current.expiresAt - now() < RENEW_EARLY_MS) {
            try {
                renewLocked()
            } catch (failure: SignInExpired) {
                throw failure
            } catch (failure: IOException) {
                // The old token may still work for a few minutes, and if not, the request reports the problem.
                if (current.expiresAt <= now()) throw failure
            }
        }
        current.accessToken
    }

    override suspend fun renew(rejected: String): String = lock.withLock {
        if (current.accessToken == rejected) renewLocked()
        current.accessToken
    }

    // Leaving a screen must not lose a token that PostHog has already handed out.
    private suspend fun renewLocked() = withContext(NonCancellable) {
        try {
            current = client.refresh(current, now())
        } catch (failure: OAuthException) {
            throw if (failure.code == "invalid_grant" || failure.code == "invalid_client") SignInExpired() else failure
        }
        save(current)
    }

    private companion object {
        const val RENEW_EARLY_MS = 5 * 60 * 1000L
    }
}
