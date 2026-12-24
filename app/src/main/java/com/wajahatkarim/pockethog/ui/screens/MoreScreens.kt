package com.wajahatkarim.pockethog.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.BuildConfig
import com.wajahatkarim.pockethog.PocketHogApp
import com.wajahatkarim.pockethog.data.Credential
import com.wajahatkarim.pockethog.data.ErrorIssue
import com.wajahatkarim.pockethog.data.Fetched
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.IssueSort
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.ThemeMode
import com.wajahatkarim.pockethog.data.WebBreakdown
import com.wajahatkarim.pockethog.data.WebMetric
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.Route
import com.wajahatkarim.pockethog.ui.charts.RankedBars
import com.wajahatkarim.pockethog.ui.charts.Sparkline
import com.wajahatkarim.pockethog.ui.components.ChipRow
import com.wajahatkarim.pockethog.ui.components.IconTile
import com.wajahatkarim.pockethog.ui.components.ListRow
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.PagedList
import com.wajahatkarim.pockethog.ui.components.Panel
import com.wajahatkarim.pockethog.ui.components.ResourceList
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.SearchBox
import com.wajahatkarim.pockethog.ui.components.SectionTitle
import com.wajahatkarim.pockethog.ui.components.Tag
import com.wajahatkarim.pockethog.ui.components.pagedViewModel
import com.wajahatkarim.pockethog.ui.components.resourceViewModel
import com.wajahatkarim.pockethog.ui.theme.chart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SOURCE_URL = "https://github.com/wajahatkarim3/PocketHog-Android"

fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
}

private val app: PocketHogApp @Composable get() = LocalContext.current.applicationContext as PocketHogApp

@Composable
fun MoreScreen(open: (Route) -> Unit) {
    val repository = LocalRepository.current
    val session = repository.session
    val context = LocalContext.current
    val app = app
    val scope = rememberCoroutineScope()
    val theme by app.sessionStore.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
    var confirming by rememberSaveable { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }
    val cacheSize by produceState(0L, cleared) { value = withContext(Dispatchers.IO) { app.responseCache.sizeBytes() } }

    Screen("More") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Panel(padding = 0.dp) {
                    ListRow("Web analytics", "Visitors, pages and referrers", leading = { IconTile(Icons.Rounded.Language) }) { open(Route.WebAnalytics) }
                    ListRow("Error tracking", "Exceptions your users hit", leading = { IconTile(Icons.Rounded.BugReport) }) { open(Route.Errors) }
                    ListRow("People", "Profiles, events and replays", leading = { IconTile(Icons.Rounded.People) }) { open(Route.Persons) }
                    ListRow("Feature flags", "Rollouts and conditions", leading = { IconTile(Icons.Rounded.Flag) }) { open(Route.Flags) }
                }
            }
            item {
                SectionTitle("Project")
                Panel(padding = 0.dp) {
                    ListRow(session.projectName, if (session.demo) "Made-up data, nothing leaves your phone" else "${session.userEmail} · ${session.host.removePrefix("https://")}", leading = { IconTile(Icons.Rounded.SwapHoriz) }) { open(Route.Projects) }
                    if (!session.demo) ListRow("Open in PostHog", "Edit things on the web", leading = { IconTile(Icons.AutoMirrored.Rounded.OpenInNew) }) { context.openUrl(session.webUrl) }
                }
            }
            item {
                SectionTitle("Appearance")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(theme == mode, { scope.launch { app.sessionStore.setTheme(mode) } }, SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size, MaterialTheme.shapes.small)) {
                            Text(mode.name.lowercase().replaceFirstChar(Char::uppercase))
                        }
                    }
                }
            }
            item {
                SectionTitle("About")
                Panel(padding = 0.dp) {
                    ListRow("Read-only", "PocketHog can't change anything in PostHog", leading = { IconTile(Icons.Rounded.Lock) })
                    ListRow("Clear saved responses", "${Format.compact(cacheSize / 1024)} KB on this phone", leading = { IconTile(Icons.Rounded.DeleteSweep) }) {
                        scope.launch {
                            withContext(Dispatchers.IO) { app.responseCache.clear() }
                            cleared = !cleared
                        }
                    }
                    ListRow("Source code", "Open source under the MIT license", leading = { IconTile(Icons.Rounded.Code) }) { context.openUrl(SOURCE_URL) }
                    ListRow("Licenses", "The open source work PocketHog uses", leading = { IconTile(Icons.Rounded.Description) }) { open(Route.Licenses) }
                }
            }
            item {
                TextButton({ confirming = true }, Modifier.fillMaxWidth()) { Text(if (session.demo) "Leave demo" else "Sign out", color = MaterialTheme.colorScheme.error) }
                MutedText("PocketHog ${BuildConfig.VERSION_NAME}. An independent app, not made or endorsed by PostHog.", Modifier.padding(bottom = 24.dp))
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(if (session.demo) "Leave demo?" else "Sign out?") },
            text = { Text(if (session.demo) "You can come back to it any time."
                    else if (session.credential is Credential.OAuth) "This ends PocketHog's access and deletes every saved response from this phone."
                    else "This deletes your key and every saved response from this phone. The key itself keeps working until you delete it in PostHog.") },
            confirmButton = {
                TextButton({
                    scope.launch { app.signOut(session) }
                }) { Text(if (session.demo) "Leave demo" else "Sign out") }
            },
            dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ProjectsScreen(onBack: () -> Unit) {
    val session = LocalRepository.current.session
    val app = app
    val scope = rememberCoroutineScope()
    val model = resourceViewModel("projects") { flow { emit(Fetched(PostHogRepository.account(app.transport(session)), System.currentTimeMillis())) } }
    val state by model.state.collectAsStateWithLifecycle()
    Screen("Switch project", onBack) { padding ->
        if (session.demo) {
            MutedText("The demo has one project. Leave the demo from More to connect your own.", Modifier.padding(padding).padding(16.dp))
            return@Screen
        }
        ResourceList(state, model::refresh, padding) { account ->
            account.projects.groupBy { it.organization }.forEach { (organization, projects) ->
                item(key = organization) {
                    SectionTitle(organization)
                    Panel(padding = 0.dp) {
                        projects.forEach { project ->
                            ListRow(
                                project.name, leading = { IconTile(Icons.Rounded.Folder) },
                                trailing = if (project.id == session.projectId) { { Icon(Icons.Rounded.Check, "Current project", tint = MaterialTheme.colorScheme.primary) } } else null,
                            ) {
                                if (project.id == session.projectId) onBack()
                                else scope.launch { app.sessionStore.setProject(project) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val periods = listOf("-24h" to "24 hours", "-7d" to "7 days", "-30d" to "30 days")

@Composable
fun ErrorsScreen(open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    var period by rememberSaveable { mutableStateOf("-7d") }
    var sort by rememberSaveable { mutableStateOf(IssueSort.OCCURRENCES) }
    val model = pagedViewModel("issues:$period:$sort") { cursor, force -> repository.issues(period, sort, cursor, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen(
        "Error tracking", onBack,
        header = {
            ChipRow(periods, periods.first { it.first == period }, { it.second }, { period = it.first })
            ChipRow(IssueSort.entries, sort, { it.label }, { sort = it })
        },
    ) { padding ->
        PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No active errors", "Nothing broke in this period.") { issue ->
            IssueRow(issue) { open(Route.ErrorDetail(issue.id, issue.name, issue.description, period)) }
        }
    }
}

@Composable
fun IssueRow(issue: ErrorIssue, onClick: () -> Unit) {
    ListRow(
        issue.name, issue.description.ifBlank { "Last seen ${Format.ago(issue.lastSeen)}" },
        trailing = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                Text(Format.compact(issue.occurrences), style = MaterialTheme.typography.labelLarge)
                if (issue.volume.any { it > 0 }) Sparkline(issue.volume, MaterialTheme.chart.series[1], Modifier.width(72.dp).height(18.dp))
            }
        },
        onClick = onClick,
    )
}

@Composable
fun ErrorDetailScreen(route: Route.ErrorDetail, open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    val model = resourceViewModel("issue:${route.id}:${route.dateFrom}") { force -> repository.issueOccurrences(route.id, route.dateFrom, force) }
    val state by model.state.collectAsStateWithLifecycle()
    var appOnly by rememberSaveable { mutableStateOf(true) }
    Screen(route.name, onBack) { padding ->
        ResourceList(state, model::refresh, padding) { occurrences ->
            item { Text(route.description, style = MaterialTheme.typography.bodyLarge) }
            val latest = occurrences.firstOrNull()
            if (latest == null) item { MutedText("No occurrences in this period") }
            else {
                item {
                    Panel {
                        Text("Stack trace", style = MaterialTheme.typography.titleSmall)
                        val own = latest.frames.filter { it.inApp }
                        val frames = if (appOnly && own.isNotEmpty()) own else latest.frames
                        if (frames.isEmpty()) MutedText("PostHog has no stack trace for this error")
                        frames.forEach { frame ->
                            Column(Modifier.padding(top = 12.dp)) {
                                Text(frame.function, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                                MutedText(frame.source + (frame.line?.let { ":$it" } ?: ""))
                            }
                        }
                        val hidden = latest.frames.size - own.size
                        if (own.isNotEmpty() && hidden > 0) {
                            TextButton({ appOnly = !appOnly }) { Text(if (appOnly) "Show $hidden library frames" else "Show only your code") }
                        }
                    }
                }
                item { SectionTitle("Latest occurrences") }
                items(occurrences) { occurrence ->
                    Panel(padding = 0.dp) {
                        val session = occurrence.sessionId
                        ListRow(
                            Format.dateTime(occurrence.at), occurrence.platform,
                            trailing = if (session != null) { { Tag("Replay", MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer) } } else null,
                            onClick = session?.let { { open(Route.Replay(it)) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FlagsScreen(onBack: () -> Unit) {
    val repository = LocalRepository.current
    var search by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    val model = pagedViewModel("flags:$search") { cursor, force -> repository.flags(cursor, search, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen("Feature flags", onBack, header = { SearchBox("Search flags", { search = it }) }) { padding ->
        PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No feature flags", if (search.isBlank()) "Flags you make in PostHog show up here." else "Nothing matches “$search”.") { flag ->
            Column {
                ListRow(
                    flag.key, flag.name,
                    trailing = {
                        if (flag.active) Tag("On", MaterialTheme.colorScheme.onPrimaryContainer, MaterialTheme.colorScheme.primaryContainer) else Tag("Off")
                    },
                ) { expanded = if (expanded == flag.id) null else flag.id }
                if (expanded == flag.id) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        flag.groups.forEach { group ->
                            val who = if (group.conditions.isEmpty()) "everyone" else "people where ${group.conditions.joinToString(" and ")}"
                            Text("${Format.percent(group.rollout ?: 100.0)} of $who", style = MaterialTheme.typography.bodyMedium)
                        }
                        flag.variants.forEach { Text("Variant ${it.key}: ${Format.percent(it.rollout)}", style = MaterialTheme.typography.bodyMedium) }
                        MutedText("Created ${Format.ago(flag.createdAt)}")
                    }
                }
            }
        }
    }
}

private val webLabels = mapOf("visitors" to "Visitors", "views" to "Page views", "sessions" to "Sessions", "session duration" to "Session length", "bounce rate" to "Bounce rate")

@Composable
fun WebAnalyticsScreen(onBack: () -> Unit) {
    val repository = LocalRepository.current
    var period by rememberSaveable { mutableStateOf("-7d") }
    var breakdown by rememberSaveable { mutableStateOf(WebBreakdown.PAGE) }
    val overview = resourceViewModel("web:$period") { force -> repository.webOverview(period, force) }
    val table = resourceViewModel("web:$period:$breakdown") { force -> repository.webBreakdown(breakdown, period, force) }
    val state by overview.state.collectAsStateWithLifecycle()
    val rows by table.state.collectAsStateWithLifecycle()
    Screen(
        "Web analytics", onBack,
        header = { ChipRow(periods, periods.first { it.first == period }, { it.second }, { period = it.first }) },
    ) { padding ->
        ResourceList(state, { overview.refresh(); table.refresh() }, padding) { metrics ->
            items(metrics.filter { it.key in webLabels }.chunked(2)) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { metric ->
                        Panel(Modifier.weight(1f)) {
                            Text(webLabels.getValue(metric.key), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(metric.shown(), style = MaterialTheme.typography.headlineSmall)
                            metric.changePercent?.let { ChangeText(it, metric.increaseIsBad) } ?: MutedText("No earlier data")
                        }
                    }
                }
            }
            item {
                SectionTitle("Visitors by")
                ChipRow(WebBreakdown.entries, breakdown, { it.label }, { breakdown = it }, inset = 0.dp)
                Panel(Modifier.padding(top = 8.dp)) {
                    Loaded(rows) { items ->
                        if (items.isEmpty()) MutedText("No visitors in this period") else RankedBars(items.map { (if (it.first == "\$direct") "Direct" else it.first) to it.second }, limit = 10)
                    }
                }
            }
        }
    }
}

private fun WebMetric.shown(): String = when {
    value == null -> "–"
    kind == "duration_s" -> Format.duration(value)
    kind == "percentage" -> Format.percent(value)
    else -> Format.compact(value)
}

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val text by produceState("") { value = withContext(Dispatchers.IO) { context.assets.open("licenses.txt").bufferedReader().readText() } }
    Screen("Licenses", onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            items(text.split("\n\n")) { Text(it, Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodySmall) }
        }
    }
}
