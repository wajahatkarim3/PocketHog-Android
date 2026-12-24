package com.wajahatkarim.pockethog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.DashboardTile
import com.wajahatkarim.pockethog.data.Delta
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.Insight
import com.wajahatkarim.pockethog.data.InsightContent
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.Route
import com.wajahatkarim.pockethog.ui.charts.DataTable
import com.wajahatkarim.pockethog.ui.charts.FunnelChart
import com.wajahatkarim.pockethog.ui.charts.RankedBars
import com.wajahatkarim.pockethog.ui.charts.RetentionGrid
import com.wajahatkarim.pockethog.ui.charts.TimeSeriesChart
import com.wajahatkarim.pockethog.ui.charts.asTable
import com.wajahatkarim.pockethog.ui.components.ChipRow
import com.wajahatkarim.pockethog.ui.components.IconTile
import com.wajahatkarim.pockethog.ui.components.ListRow
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.PagedList
import com.wajahatkarim.pockethog.ui.components.Panel
import com.wajahatkarim.pockethog.ui.components.ResourceList
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.SearchBox
import com.wajahatkarim.pockethog.ui.components.Skeleton
import com.wajahatkarim.pockethog.ui.components.SkeletonList
import com.wajahatkarim.pockethog.ui.components.Tag
import com.wajahatkarim.pockethog.ui.components.describe
import com.wajahatkarim.pockethog.ui.components.pagedViewModel
import com.wajahatkarim.pockethog.ui.components.resourceViewModel
import com.wajahatkarim.pockethog.ui.theme.chart

@Composable
fun DeltaText(delta: Delta, increaseIsBad: Boolean = false, suffix: String = "") {
    val percent = delta.percent
    if (percent == null) MutedText(if (delta.current == 0.0) "No change" else "New")
    else ChangeText(percent, increaseIsBad, suffix)
}

@Composable
fun ChangeText(percent: Double, increaseIsBad: Boolean = false, suffix: String = "") {
    val up = percent >= 0
    val color = if (up != increaseIsBad) MaterialTheme.chart.good else MaterialTheme.chart.bad
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (up) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown, null, Modifier.height(16.dp), color)
        Text(Format.change(percent) + suffix, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

/** Draws any insight. [compact] is the shorter form for dashboard tiles. */
@Composable
fun InsightBody(content: InsightContent, compact: Boolean) {
    when (content) {
        InsightContent.NotComputed -> MutedText("PostHog hasn't computed this yet")
        InsightContent.Empty -> MutedText("No matching data in this period")
        is InsightContent.Unsupported -> MutedText("PocketHog can't draw ${content.kind} yet. Open it in PostHog on the web.")
        is InsightContent.TimeSeries -> TimeSeriesChart(content, height = if (compact) 160.dp else 260.dp)
        is InsightContent.Number -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(content.format.format(content.value), style = MaterialTheme.typography.displaySmall)
            content.previous?.let { DeltaText(Delta(content.value, it), suffix = " vs previous") }
        }
        is InsightContent.Ranked -> RankedBars(content.items, content.format, if (compact) 6 else 50)
        is InsightContent.Funnel -> FunnelChart(content)
        is InsightContent.Retention -> RetentionGrid(content, if (compact) 6 else Int.MAX_VALUE)
        is InsightContent.Table -> DataTable(content, if (compact) 6 else 200)
    }
}

fun insightIcon(kind: String): ImageVector = when (kind) {
    "Funnels" -> Icons.Rounded.FilterAlt
    "Retention" -> Icons.Rounded.Repeat
    "Paths" -> Icons.Rounded.Route
    "SQL" -> Icons.Rounded.TableChart
    "Trends" -> Icons.Rounded.Timeline
    else -> Icons.Rounded.BarChart
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(open: (Route) -> Unit) {
    val repository = LocalRepository.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    Screen(
        title = "Insights",
        header = {
            SearchBox("Search dashboards and insights", { search = it })
            PrimaryTabRow(tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("Dashboards", "Saved insights").forEachIndexed { index, label -> Tab(tab == index, { tab = index }, text = { Text(label) }) }
            }
        },
    ) { padding ->
        if (tab == 0) {
            val model = pagedViewModel("dashboards:$search") { cursor, force -> repository.dashboards(cursor, search, force) }
            val state by model.state.collectAsStateWithLifecycle()
            PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No dashboards", if (search.isBlank()) "Dashboards you make in PostHog show up here." else "Nothing matches “$search”.") {
                ListRow(
                    it.name, it.description,
                    leading = { IconTile(Icons.Rounded.SpaceDashboard) },
                    trailing = if (it.pinned) { { Icon(Icons.Rounded.PushPin, "Pinned", Modifier.height(18.dp), MaterialTheme.colorScheme.tertiary) } } else null,
                ) { open(Route.Dashboard(it.id, it.name)) }
            }
        } else {
            val model = pagedViewModel("insights:$search") { cursor, force -> repository.insights(cursor, search, force) }
            val state by model.state.collectAsStateWithLifecycle()
            PagedList(state, model::refresh, model::loadMore, padding, { it.id }, "No saved insights", if (search.isBlank()) "Insights you save in PostHog show up here." else "Nothing matches “$search”.") {
                ListRow(it.name, it.description, leading = { IconTile(insightIcon(it.kind)) }, trailing = { Tag(it.kind) }) { open(Route.Insight(it.id, it.name)) }
            }
        }
    }
}

@Composable
fun DashboardScreen(route: Route.Dashboard, open: (Route) -> Unit, onBack: () -> Unit) {
    val repository = LocalRepository.current
    val model = resourceViewModel("dashboard:${route.id}") { force -> repository.dashboard(route.id, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen(route.name, onBack) { padding ->
        ResourceList(state, model::refresh, padding, skeleton = { SkeletonList(3, 240.dp) }) { dashboard ->
            if (dashboard.tiles.isEmpty()) item { MutedText("This dashboard has no insights") }
            dashboard.tiles.forEach { tile ->
                item(key = tile.id) {
                    if (tile.insight == null) Panel { Text(tile.text.orEmpty(), style = MaterialTheme.typography.bodyMedium) }
                    else Tile(tile, tile.insight, route.id, open)
                }
            }
        }
    }
}

/** A tile PostHog had no cached result for asks for it only once it scrolls into view. */
@Composable
private fun Tile(tile: DashboardTile, insight: Insight, dashboardId: Long, open: (Route) -> Unit) {
    val repository = LocalRepository.current
    InsightPanel(insight, { open(Route.Insight(insight.id, insight.name, dashboardId)) }) {
        if (insight.content != InsightContent.NotComputed) InsightBody(insight.content, compact = true)
        else {
            val model = resourceViewModel("tile:$dashboardId:${tile.id}") { force -> repository.insight(insight.id, null, dashboardId, force) }
            val state by model.state.collectAsStateWithLifecycle()
            val loaded = state.data
            val error = state.error
            when {
                loaded != null -> InsightBody(loaded.content, compact = true)
                error != null -> MutedText(describe(error).first)
                else -> Skeleton(Modifier.fillMaxWidth().height(140.dp))
            }
        }
    }
}

@Composable
private fun InsightPanel(insight: Insight, onClick: () -> Unit, content: @Composable () -> Unit) {
    Panel(onClick = onClick) {
        Text(insight.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (insight.description.isNotBlank()) MutedText(insight.description)
        Column(Modifier.padding(top = 14.dp)) { content() }
    }
}

private val insightPeriods = listOf(null to "As saved", "-7d" to "7 days", "-30d" to "30 days", "-90d" to "90 days")

@Composable
fun InsightScreen(route: Route.Insight, onBack: () -> Unit) {
    val repository = LocalRepository.current
    var period by rememberSaveable { mutableStateOf<String?>(null) }
    val model = resourceViewModel("insight:${route.id}:$period") { force -> repository.insight(route.id, period, route.dashboardId, force) }
    val state by model.state.collectAsStateWithLifecycle()
    Screen(
        route.name, onBack,
        header = { ChipRow(insightPeriods, insightPeriods.first { it.first == period }, { it.second }, { period = it.first }) },
    ) { padding ->
        ResourceList(state, model::refresh, padding, skeleton = { SkeletonList(1, 300.dp) }) { insight ->
            if (insight.description.isNotBlank()) item { MutedText(insight.description) }
            item { Panel { InsightBody(insight.content, compact = false) } }
            insight.content.asTable()?.let { table ->
                item {
                    Panel {
                        Text("Data", style = MaterialTheme.typography.titleSmall)
                        DataTable(table)
                    }
                }
            }
            insight.computedAt?.let { item { MutedText("PostHog computed this ${Format.ago(it)}") } }
        }
    }
}
