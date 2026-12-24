package com.wajahatkarim.pockethog.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.EventRow
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.RecordingFilter
import com.wajahatkarim.pockethog.data.parseInstant
import com.wajahatkarim.pockethog.net.str
import com.wajahatkarim.pockethog.net.text
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.Route
import com.wajahatkarim.pockethog.ui.components.DetailRow
import com.wajahatkarim.pockethog.ui.components.IconTile
import com.wajahatkarim.pockethog.ui.components.ListRow
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.PagedList
import com.wajahatkarim.pockethog.ui.components.Panel
import com.wajahatkarim.pockethog.ui.components.ResourceList
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.SearchBox
import com.wajahatkarim.pockethog.ui.components.pagedViewModel
import com.wajahatkarim.pockethog.ui.components.resourceViewModel
import kotlinx.serialization.json.JsonObject

@Composable
fun ActivityScreen(open: (Route) -> Unit) {
    val repository = LocalRepository.current
    var search by rememberSaveable { mutableStateOf("") }
    val model = pagedViewModel("events:$search") { cursor, force -> repository.events(search, null, cursor, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen("Activity", subtitle = "Events from the last 7 days", header = { SearchBox("Search event names", { search = it }) }) { padding ->
        PagedList(state, model::refresh, model::loadMore, padding, { it.uuid }, "No events", if (search.isBlank()) "Nothing arrived in the last 7 days." else "No event name contains “$search”.") {
            EventListRow(it, open)
        }
    }
}

private fun eventIcon(event: String): ImageVector = when (event) {
    "\$pageview", "\$screen", "\$pageleave" -> Icons.Rounded.Visibility
    "\$autocapture", "\$rageclick" -> Icons.Rounded.AdsClick
    "\$exception" -> Icons.Rounded.BugReport
    else -> Icons.Rounded.Bolt
}

@Composable
private fun EventListRow(row: EventRow, open: (Route) -> Unit) {
    val failed = row.event == "\$exception"
    ListRow(
        Format.eventName(row.event),
        listOf(row.person, row.location).filter { it.isNotBlank() }.joinToString(" · "),
        leading = {
            if (failed) IconTile(eventIcon(row.event), MaterialTheme.colorScheme.onErrorContainer, MaterialTheme.colorScheme.errorContainer)
            else IconTile(eventIcon(row.event))
        },
        trailing = { MutedText(Format.ago(row.at)) },
    ) { open(Route.Event(row.uuid, row.event, row.rawTimestamp, row.person)) }
}

@Composable
fun EventScreen(route: Route.Event, open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    val model = resourceViewModel("event:${route.uuid}") { repository.eventProperties(route.uuid, route.at) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen(Format.eventName(route.name), onBack, subtitle = "${route.person} · ${Format.dateTime(parseInstant(route.at))}") { padding ->
        ResourceList(state, model::refresh, padding) { properties ->
            properties.str("\$session_id")?.let { sessionId ->
                item { FilledTonalButton({ open(Route.Replay(sessionId)) }) { Text("Watch this session") } }
            }
            propertyPanels(properties)
        }
    }
}

/** Your own properties first. PostHog's automatic ones start with a dollar sign. */
private fun androidx.compose.foundation.lazy.LazyListScope.propertyPanels(properties: JsonObject) {
    val (automatic, own) = properties.entries.sortedBy { it.key }.partition { it.key.startsWith("$") }
    listOf("Properties" to own, "PostHog properties" to automatic).forEach { (title, entries) ->
        if (entries.isEmpty()) return@forEach
        item(key = title) {
            Panel {
                Text(title, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Column {
                        entries.forEachIndexed { index, (name, value) ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailRow(name, (value.text() ?: value.toString()).take(600))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersonsScreen(open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    var search by rememberSaveable { mutableStateOf("") }
    val model = pagedViewModel("persons:$search") { cursor, force -> repository.persons(cursor, search, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen("People", onBack, header = { SearchBox("Search by email or ID", { search = it }) }) { padding ->
        PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No people", if (search.isBlank()) "People show up once your app identifies them." else "Nobody matches “$search”.") {
            ListRow(it.name, "First seen ${Format.ago(it.createdAt)}", leading = { IconTile(Icons.Rounded.Person) }) { open(Route.Person(it.id, it.name)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(route: Route.Person, open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Screen(
        route.name, onBack,
        header = {
            PrimaryTabRow(tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("Profile", "Events", "Replays").forEachIndexed { index, label -> Tab(tab == index, { tab = index }, text = { Text(label) }) }
            }
        },
    ) { padding ->
        when (tab) {
            0 -> {
                val model = resourceViewModel("person:${route.id}") { repository.person(route.id) }
                val state by model.state.collectAsStateWithLifecycle()
                ResourceList(state, model::refresh, padding) { person ->
                    item {
                        Panel {
                            DetailRow("First seen", Format.dateTime(person.createdAt))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailRow("Distinct ID", person.distinctId)
                        }
                    }
                    propertyPanels(person.properties)
                }
            }
            1 -> {
                val model = pagedViewModel("person-events:${route.id}") { cursor, force -> repository.events("", route.id, cursor, force) }
                val state by model.state.collectAsStateWithLifecycle()
                PagedList(state, model::refresh, model::loadMore, padding, { it.uuid }, "No events", "Nothing from this person in the last 7 days.") { EventListRow(it, open) }
            }
            else -> {
                val filter = RecordingFilter(dateFrom = "-30d", personId = route.id)
                val model = pagedViewModel("person-replays:${route.id}") { cursor, force -> repository.recordings(filter, cursor, force) }
                val state by model.state.collectAsStateWithLifecycle()
                PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No recordings", "No session from this person in the last 30 days was recorded.") { RecordingRow(it) { open(Route.Replay(it.id)) } }
            }
        }
    }
}
