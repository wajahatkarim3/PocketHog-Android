package com.wajahatkarim.pockethog.ui.screens

import androidx.activity.compose.BackHandler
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
import com.wajahatkarim.pockethog.PocketHogApp
import com.wajahatkarim.pockethog.R
import com.wajahatkarim.pockethog.data.Account
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.Project
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.demo.DemoTransport
import com.wajahatkarim.pockethog.net.ApiException
import com.wajahatkarim.pockethog.net.HttpTransport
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

/** The least a key needs for every screen. All of them only read. */
val REQUIRED_SCOPES = listOf(
    "user:read", "organization:read", "project:read", "query:read", "insight:read", "dashboard:read",
    "session_recording:read", "error_tracking:read", "person:read", "feature_flag:read",
)

@Composable
fun OnboardingScreen() {
    val app = LocalContext.current.applicationContext as PocketHogApp
    val scope = rememberCoroutineScope()
    var connecting by rememberSaveable { mutableStateOf(false) }
    if (connecting) ConnectScreen { connecting = false }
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
            { scope.launch { app.sessionStore.save(Session("https://demo.invalid", "", DemoTransport.PROJECT_ID, DemoTransport.PROJECT_NAME, "", demo = true)) } },
            Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Try the demo") }
        Spacer(Modifier.height(24.dp))
        MutedText("Free and open source. An independent app, not made or endorsed by PostHog.")
    }
}

@Composable
private fun ConnectScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PocketHogApp
    val scope = rememberCoroutineScope()
    var region by rememberSaveable { mutableStateOf(Region.US) }
    var customHost by rememberSaveable { mutableStateOf("") }
    // Not saveable, so the key never lands in the saved state Android writes to disk.
    var key by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var account by remember { mutableStateOf<Account?>(null) }

    val host = if (region != Region.SELF_HOSTED) region.host else customHost.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }
    fun save(project: Project) {
        scope.launch { app.sessionStore.save(Session(host, key.trim(), project.id, project.name, account?.email.orEmpty())) }
    }
    fun connect() {
        if (key.isBlank() || busy) return
        error = when {
            key.trim().startsWith("phc_") -> "That is a project key. PocketHog needs a personal key, which starts with phx_."
            host.toHttpUrlOrNull()?.isHttps != true -> "Enter an address that starts with https://"
            else -> null
        }
        if (error == null) scope.launch {
            busy = true
            try {
                val result = PostHogRepository.account(HttpTransport(host, key.trim()))
                account = result
                if (result.projects.isEmpty()) {
                    account = null
                    error = "This key can't open any project"
                } else result.projects.singleOrNull()?.let(::save)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = if (failure is ApiException && failure.status == 401) "PostHog rejected this key. Check that you copied all of it and picked the right region."
                else describe(failure).let { "${it.first}. ${it.second}" }
            } finally {
                busy = false
            }
        }
    }
    val goBack = { if (account != null) account = null else onBack() }
    BackHandler(onBack = goBack)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        IconButton(goBack, Modifier.padding(top = 8.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        val found = account
        if (found != null) {
            Text("Pick a project", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            found.projects.groupBy { it.organization }.forEach { (organization, projects) ->
                MutedText(organization)
                Panel(padding = 0.dp) { projects.forEach { project -> ListRow(project.name, leading = { IconTile(Icons.Rounded.Folder) }) { save(project) } } }
            }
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
                customHost, { customHost = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, placeholder = { Text("posthog.example.com") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            )
        }
        Panel {
            Text("Make a personal API key", style = MaterialTheme.typography.titleSmall)
            MutedText("In PostHog, open Settings, then Personal API keys. Give the key only these scopes:", Modifier.padding(vertical = 8.dp))
            Text(REQUIRED_SCOPES.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
            TextButton({ context.openUrl("$host/settings/user-api-keys") }, enabled = host.toHttpUrlOrNull() != null) { Text("Open PostHog settings") }
        }
        OutlinedTextField(
            key, { key = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Personal API key") }, placeholder = { Text("phx_…") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = error != null,
            supportingText = { Text(error ?: "Encrypted on this phone and sent only to ${host.removePrefix("https://").ifBlank { "your server" }}") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); connect() }),
        )
        Button(
            onClick = ::connect,
            modifier = Modifier.fillMaxWidth().height(56.dp), enabled = key.isNotBlank() && !busy,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Connect")
        }
        Spacer(Modifier.height(24.dp))
    }
}
