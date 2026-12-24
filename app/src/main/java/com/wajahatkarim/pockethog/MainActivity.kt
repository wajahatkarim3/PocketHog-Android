package com.wajahatkarim.pockethog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.data.ThemeMode
import com.wajahatkarim.pockethog.ui.MainNavigation
import com.wajahatkarim.pockethog.ui.screens.OnboardingScreen
import com.wajahatkarim.pockethog.ui.theme.PocketHogTheme
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private sealed interface Start {
        data object Loading : Start
        data class Ready(val session: Session?) : Start
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as PocketHogApp
        val starts = app.sessionStore.session.map { Start.Ready(it) }
        setContent {
            val theme by app.sessionStore.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val start by starts.collectAsStateWithLifecycle(Start.Loading)
            PocketHogTheme(theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val current = start) {
                        Start.Loading -> Unit
                        is Start.Ready -> {
                            val session = current.session
                            // A new project gets a new navigation tree, so nothing from the old one stays on screen.
                            if (session == null) OnboardingScreen()
                            else key(session.host, session.projectId, session.apiKey) {
                                MainNavigation(remember { app.repository(session) })
                            }
                        }
                    }
                }
            }
        }
    }
}
