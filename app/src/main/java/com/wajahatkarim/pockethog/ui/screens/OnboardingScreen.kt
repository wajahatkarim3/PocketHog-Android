package com.wajahatkarim.pockethog.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.PocketHogApp
import com.wajahatkarim.pockethog.R
import com.wajahatkarim.pockethog.data.Account
import com.wajahatkarim.pockethog.data.Credential
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.Project
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.data.SignInDenied
import com.wajahatkarim.pockethog.data.SignInState
import com.wajahatkarim.pockethog.demo.DemoTransport
import com.wajahatkarim.pockethog.net.ApiException
import com.wajahatkarim.pockethog.net.FixedToken
import com.wajahatkarim.pockethog.net.HttpTransport
import com.wajahatkarim.pockethog.net.OAuthClient
import com.wajahatkarim.pockethog.net.OAuthException
import com.wajahatkarim.pockethog.ui.components.IconTile
import com.wajahatkarim.pockethog.ui.components.ListRow
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.Panel
import com.wajahatkarim.pockethog.ui.components.describe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private enum class Region(val label: String, val host: String) {
    US("US Cloud", "https://us.posthog.com"),
    EU("EU Cloud", "https://eu.posthog.com"),
    SELF_HOSTED("Self-hosted", ""),
}

@Composable
fun OnboardingScreen() {
    val app = LocalContext.current.applicationContext as PocketHogApp
    val scope = rememberCoroutineScope()
    var connecting by rememberSaveable { mutableStateOf(false) }
    val signIn by app.signIn.state.collectAsStateWithLifecycle()
    if (connecting || signIn != SignInState.Idle) ConnectScreen(signIn) { connecting = false }
    else Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(48.dp))
        Image(painterResource(R.drawable.ic_pockethog), null, Modifier.size(132.dp))
        Spacer(Modifier.height(32.dp))
        Text("Your PostHog project, in your pocket", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            "Check dashboards, watch session replays and follow errors. PocketHog only reads, so you can't break anything from the bus.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(40.dp))
        Button({ connecting = true }, Modifier.fillMaxWidth().height(56.dp)) { Text("Connect PostHog") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            { scope.launch { app.sessionStore.save(Session("https://demo.invalid", Credential.Demo, DemoTransport.PROJECT_ID, DemoTransport.PROJECT_NAME, "")) } },
            Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Try the demo") }
        Spacer(Modifier.height(24.dp))
        MutedText("Free and open source. An independent app, not made or endorsed by PostHog.")
    }
}

@Composable
private fun ConnectScreen(signIn: SignInState, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PocketHogApp
    val scope = rememberCoroutineScope()
    var region by rememberSaveable { mutableStateOf(Region.US) }
    var customHost by rememberSaveable { mutableStateOf("") }
    var usingKey by rememberSaveable { mutableStateOf(false) }
    // Not saveable, so the key never lands in the saved state Android writes to disk.
    var key by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<SignedIn?>(null) }

    val host = if (region != Region.SELF_HOSTED) region.host else customHost.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }
    val validHost = host.toHttpUrlOrNull()?.isHttps == true

    fun save(signedIn: SignedIn, project: Project) {
        scope.launch {
            app.sessionStore.save(Session(signedIn.host, signedIn.credential, project.id, project.name, signedIn.account.email))
            app.signIn.reset()
        }
    }

    fun accept(signedIn: SignedIn) {
        val projects = signedIn.account.projects
        if (projects.isEmpty()) {
            error = "You gave PocketHog no project it can open"
            app.signIn.reset()
        } else {
            found = signedIn
            projects.singleOrNull()?.let { save(signedIn, it) }
        }
    }

    LaunchedEffect(signIn) {
        when (signIn) {
            is SignInState.SignedIn -> accept(SignedIn(signIn.host, signIn.credential, signIn.account))
            is SignInState.Failed -> error = explain(signIn.error)
            else -> Unit
        }
    }

    fun attempt(block: suspend () -> Unit) {
        if (busy) return
        error = if (validHost) null else "Enter an address that starts with https://"
        if (error != null) return
        scope.launch {
            busy = true
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = explain(failure)
            } finally {
                busy = false
            }
        }
    }

    fun signInWithBrowser() = attempt { context.openBrowserTab(app.signIn.begin(host)) }

    fun connectWithKey() {
        val value = key.trim()
        if (value.isEmpty()) return
        if (value.startsWith("phc_")) {
            error = "That is a project key. PocketHog needs a personal key, which starts with phx_."
            return
        }
        attempt { accept(SignedIn(host, Credential.ApiKey(value), PostHogRepository.account(HttpTransport(host, FixedToken(value))))) }
    }

    val goBack = {
        app.signIn.reset()
        error = null
        if (found != null) found = null else if (usingKey) usingKey = false else onBack()
    }
    BackHandler(onBack = goBack)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        IconButton(goBack, Modifier.padding(top = 8.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        found?.let { signedIn ->
            Text("Pick a project", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            signedIn.account.projects.groupBy { it.organization }.forEach { (organization, projects) ->
                MutedText(organization)
                Panel(padding = 0.dp) { projects.forEach { project -> ListRow(project.name, leading = { IconTile(Icons.Rounded.Folder) }) { save(signedIn, project) } } }
            }
            return@Column
        }
        if (signIn == SignInState.Finishing) {
            Text("Signing you in", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            CircularProgressIndicator()
            return@Column
        }
        Text("Connect PostHog", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Region.entries.forEachIndexed { index, option ->
                SegmentedButton(region == option, { region = option; error = null }, SegmentedButtonDefaults.itemShape(index, Region.entries.size), icon = {}) { Text(option.label, maxLines = 1) }
            }
        }
        if (region == Region.SELF_HOSTED) {
            OutlinedTextField(
                customHost, { customHost = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Address") }, placeholder = { Text("posthog.example.com") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            )
        }
        if (!usingKey) {
            Text("Your browser opens PostHog. Sign in there and approve read-only access, then you come back here.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            BusyButton("Sign in with PostHog", busy, validHost, ::signInWithBrowser)
            TextButton({ usingKey = true; error = null }, Modifier.fillMaxWidth()) { Text("Use an API key instead") }
        } else {
            Panel {
                Text("Make a personal API key", style = MaterialTheme.typography.titleSmall)
                MutedText("In PostHog, open Settings, then Personal API keys. Give the key only these scopes:", Modifier.padding(vertical = 8.dp))
                Text(OAuthClient.SCOPES.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                TextButton({ context.openUrl("$host/settings/user-api-keys") }, enabled = validHost) { Text("Open PostHog settings") }
            }
            OutlinedTextField(
                key, { key = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Personal API key") }, placeholder = { Text("phx_…") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = error != null,
                supportingText = { Text(error ?: "Encrypted on this phone and sent only to ${host.removePrefix("https://").ifBlank { "your server" }}") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); connectWithKey() }),
            )
            BusyButton("Connect", busy, key.isNotBlank(), ::connectWithKey)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private class SignedIn(val host: String, val credential: Credential, val account: Account)

@Composable
private fun BusyButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(56.dp), enabled = enabled && !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text(text)
    }
}

private fun explain(failure: Throwable): String = when {
    failure is SignInDenied -> "You didn't approve access, so nothing was connected."
    failure is OAuthException && failure.code in setOf("http_404", "http_405", "no_client_id") -> "This server doesn't offer sign-in. Use an API key instead."
    failure is OAuthException -> "PostHog couldn't finish the sign-in (${failure.code}). Try again, or use an API key."
    failure is ApiException && failure.status == 401 -> "PostHog rejected this key. Check that you copied all of it and picked the right region."
    else -> describe(failure).let { "${it.first}. ${it.second}" }
}

private fun Context.openBrowserTab(url: String) {
    // Falls back to whichever browser the phone has when none supports tabs inside the app.
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, url.toUri())
}
