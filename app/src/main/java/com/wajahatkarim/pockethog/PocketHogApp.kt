package com.wajahatkarim.pockethog

import android.app.Application
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.data.SessionStore
import com.wajahatkarim.pockethog.demo.DemoTransport
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.ResponseCache
import com.wajahatkarim.pockethog.net.Transport
import java.io.File

class PocketHogApp : Application() {
    val sessionStore by lazy { SessionStore(this) }
    val responseCache by lazy { ResponseCache(File(cacheDir, "api")) }

    fun transport(session: Session): Transport =
        if (session.demo) DemoTransport() else HttpTransport(session.host, session.apiKey)

    fun repository(session: Session) =
        PostHogRepository(session, transport(session), responseCache.takeUnless { session.demo })
}
