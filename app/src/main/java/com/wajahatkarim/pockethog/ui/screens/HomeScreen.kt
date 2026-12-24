package com.wajahatkarim.pockethog.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.DailyStat
import com.wajahatkarim.pockethog.data.Delta
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.InsightContent
import com.wajahatkarim.pockethog.data.IssueSort
import com.wajahatkarim.pockethog.data.RecordingFilter
import com.wajahatkarim.pockethog.data.Series
import com.wajahatkarim.pockethog.data.Totals
import com.wajahatkarim.pockethog.data.ValueFormat
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.Route
import com.wajahatkarim.pockethog.ui.charts.RankedBars
import com.wajahatkarim.pockethog.ui.charts.TimeSeriesChart
import com.wajahatkarim.pockethog.ui.components.ErrorMessage
import com.wajahatkarim.pockethog.ui.components.ChipRow
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.Panel
import com.wajahatkarim.pockethog.ui.components.Resource
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.SectionTitle
import com.wajahatkarim.pockethog.ui.components.Skeleton
import com.wajahatkarim.pockethog.ui.components.describe
import com.wajahatkarim.pockethog.ui.components.pagedViewModel
import com.wajahatkarim.pockethog.ui.components.resourceViewModel

private enum class Metric(val label: String, val total: (Totals) -> Delta, val daily: (DailyStat) -> Double) {
    USERS("Users", { it.users }, { it.users }),
    SESSIONS("Sessions", { it.sessions }, { it.sessions }),
    EVENTS("Events", { it.events }, { it.events }),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(open: (Route) -> Unit, openTab: (Route) -> Unit) {
    val repository = LocalRepository.current
    var days by rememberSaveable { mutableIntStateOf(7) }
    var metric by rememberSaveable { mutableStateOf(Metric.USERS) }

    val dailyModel = resourceViewModel("daily:$days") { force -> repository.daily(days, force) }
    val totalsModel = resourceViewModel("totals:$days") { force -> repository.totals(days, force) }
    val eventsModel = resourceViewModel("top:$days") { force -> repository.topEvents(days, force) }
    val issuesModel = pagedViewModel("home-issues") { cursor, force -> repository.issues("-7d", IssueSort.OCCURRENCES, cursor, force) }
    val replaysModel = pagedViewModel("home-replays") { cursor, force -> repository.recordings(RecordingFilter(), cursor, force) }

    val daily by dailyModel.state.collectAsStateWithLifecycle()
    val totals by totalsModel.state.collectAsStateWithLifecycle()
    val events by eventsModel.state.collectAsStateWithLifecycle()
    val issues by issuesModel.state.collectAsStateWithLifecycle()
    val replays by replaysModel.state.collectAsStateWithLifecycle()
    val refresh = {
        dailyModel.refresh()
        totalsModel.refresh()
        eventsModel.refresh()
        issuesModel.refresh()
        replaysModel.refresh()
    }

    Screen(
        title = repository.session.projectName,
        actions = { IconButton({ open(Route.Projects) }) { Icon(Icons.Rounded.SwapHoriz, "Switch project") } },
        header = { ChipRow(listOf(7, 30), days, { "Last $it days" }, { days = it }) },
    ) { padding ->
        PullToRefreshBox(totals.loading && totals.data != null, refresh, Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { OverviewPanel(totals, daily, metric, refresh) { metric = it } }
                item {
                    SectionTitle("Top events", "See all") { openTab(Route.Activity) }
                    Panel {
                        Loaded(events) { top ->
                            if (top.isEmpty()) MutedText("No events in this period")
                            else RankedBars(top.map { Format.eventName(it.event) to it.count })
                        }
                    }
                }
                item {
                    SectionTitle("Errors", "See all") { open(Route.Errors) }
                    Panel(padding = 0.dp) {
                        val error = issues.error
                        when {
                            issues.items.isNotEmpty() -> issues.items.take(3).forEachIndexed { index, issue ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                IssueRow(issue) { open(Route.ErrorDetail(issue.id, issue.name, issue.description, "-7d")) }
                            }
                            error != null -> MutedText(describe(error).first, Modifier.padding(16.dp))
                            issues.loading -> Skeleton(Modifier.fillMaxWidth().height(180.dp))
                            else -> MutedText("No errors in the last 7 days", Modifier.padding(16.dp))
                        }
                    }
                }
                item {
                    SectionTitle("Latest replays", "See all") { openTab(Route.Replays) }
                    Panel(Modifier.padding(bottom = 24.dp), padding = 0.dp) {
                        val error = replays.error
                        when {
                            replays.items.isNotEmpty() -> replays.items.take(3).forEachIndexed { index, recording ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                RecordingRow(recording) { open(Route.Replay(recording.id)) }
                            }
                            error != null -> MutedText(describe(error).first, Modifier.padding(16.dp))
                            replays.loading -> Skeleton(Modifier.fillMaxWidth().height(180.dp))
                            else -> MutedText("No recordings in the last 7 days", Modifier.padding(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Three numbers that double as tabs: the chosen one is the one the chart below draws. */
@Composable
private fun OverviewPanel(totals: Resource<Totals>, daily: Resource<List<DailyStat>>, metric: Metric, onRetry: () -> Unit, onSelect: (Metric) -> Unit) {
    val totalsError = totals.error
    if (totalsError != null && totals.data == null) {
        Panel { ErrorMessage(totalsError, onRetry) }
        return
    }
    Panel(padding = 0.dp) {
        Row(Modifier.padding(8.dp)) {
            Metric.entries.forEach { option ->
                val chosen = option == metric
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Tab) { onSelect(option) }
                        .semantics { selected = chosen }.padding(10.dp),
                    Arrangement.spacedBy(2.dp),
                ) {
                    Text(option.label, style = MaterialTheme.typography.labelMedium, color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    val delta = totals.data?.let(option.total)
                    if (delta == null) Skeleton(Modifier.fillMaxWidth().height(48.dp))
                    else {
                        Text(Format.compact(delta.current), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                        DeltaText(delta)
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp).clip(CircleShape), 3.dp, if (chosen) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainer)
                }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Loaded(daily, 180) { stats ->
                TimeSeriesChart(
                    InsightContent.TimeSeries(
                        stats.map { it.day.toString() }, listOf(Series(metric.label, stats.map(metric.daily))),
                        InsightContent.TimeSeries.Style.LINE, ValueFormat(),
                    ),
                )
            }
        }
    }
}

/** One part of a screen: its own loading and error states, so the parts that work still show. */
@Composable
fun <T> Loaded(resource: Resource<T>, height: Int = 160, content: @Composable (T) -> Unit) {
    val data = resource.data
    val error = resource.error
    when {
        data != null -> content(data)
        error != null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { MutedText(describe(error).let { "${it.first}. ${it.second}" }) }
        else -> Skeleton(Modifier.fillMaxWidth().height(height.dp))
    }
}
