package com.wajahatkarim.pockethog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.Recording
import com.wajahatkarim.pockethog.data.RecordingFilter
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.Route
import com.wajahatkarim.pockethog.ui.components.ChipRow
import com.wajahatkarim.pockethog.ui.components.IconTile
import com.wajahatkarim.pockethog.ui.components.ListRow
import com.wajahatkarim.pockethog.ui.components.PagedList
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.pagedViewModel

private val lengths = listOf(0 to "Any length", 5 to "Over 5s", 60 to "Over 1m", 600 to "Over 10m")

@Composable
fun ReplaysScreen(open: (Route) -> Unit) {
    val repository = LocalRepository.current
    var order by rememberSaveable { mutableStateOf(RecordingFilter.Order.NEWEST) }
    var minimum by rememberSaveable { mutableIntStateOf(0) }
    val filter = RecordingFilter(order = order, minimumSeconds = minimum)
    val model = pagedViewModel("recordings:$filter") { cursor, force -> repository.recordings(filter, cursor, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen(
        "Replays", subtitle = "Last 7 days",
        header = {
            ChipRow(RecordingFilter.Order.entries, order, { it.label }, { order = it })
            ChipRow(lengths, lengths.first { it.first == minimum }, { it.second }, { minimum = it.first })
        },
    ) { padding ->
        PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No recordings", "No session in the last 7 days matches. Check that session replay is on in your project.") {
            RecordingRow(it) { open(Route.Replay(it.id)) }
        }
    }
}

@Composable
fun RecordingRow(recording: Recording, onClick: () -> Unit) {
    val counts = listOfNotNull(
        Format.ago(recording.startTime),
        Format.count(recording.clicks, "click").takeIf { recording.clicks > 0 },
        Format.count(recording.keypresses, "key").takeIf { recording.keypresses > 0 },
        Format.path(recording.startUrl).takeIf { it.isNotBlank() },
    )
    ListRow(
        recording.person, counts.joinToString(" · "),
        leading = { IconTile(if (recording.mobile) Icons.Rounded.PhoneAndroid else Icons.Rounded.Language) },
        trailing = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (recording.ongoing) "Live" else Format.clock(recording.durationSeconds * 1000), style = MaterialTheme.typography.labelLarge)
                if (recording.consoleErrors > 0) {
                    Text(Format.count(recording.consoleErrors, "error"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        onClick = onClick,
    )
}
