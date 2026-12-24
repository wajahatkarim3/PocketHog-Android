package com.wajahatkarim.pockethog.net

/** Gives [HttpTransport] the bearer token for each request. */
interface TokenSource {
    suspend fun token(): String

    /** A new token after PostHog answered 401 to [rejected], or null when there is no way to get one. */
    suspend fun renew(rejected: String): String? = null
}

class FixedToken(private val value: String) : TokenSource {
    override suspend fun token() = value
}
