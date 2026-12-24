package com.wajahatkarim.pockethog.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.InsightContent
import com.wajahatkarim.pockethog.data.InsightContent.TimeSeries.Style
import com.wajahatkarim.pockethog.data.Series
import com.wajahatkarim.pockethog.data.ValueFormat
import com.wajahatkarim.pockethog.ui.theme.chart
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Past this many lines a chart is a tangle. The table view still lists every series. */
const val MAX_SERIES = 8

/** Clean axis steps (1, 2 or 5 times a power of ten) that cover [min] to [max] and always include zero. */
fun niceTicks(min: Double, max: Double, target: Int = 3): List<Double> {
    val low = minOf(0.0, min)
    val high = if (max <= 0 && low == 0.0) 1.0 else maxOf(0.0, max)
    val rough = (high - low) / target
    val power = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= rough * 0.999 } * power
    val first = floor(low / step).toInt()
    val last = ceil(high / step - 1e-9).toInt()
    return (first..last).map { it * step }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeSeriesChart(content: InsightContent.TimeSeries, modifier: Modifier = Modifier, height: Dp = 180.dp) {
    val colors = MaterialTheme.chart
    // Current series own the palette. A previous period is the same thing earlier, so it is gray.
    val current = content.series.filterNot { it.previous }.sortedByDescending { it.values.sum() }.take(MAX_SERIES)
        .let { top -> content.series.filter { it in top } }
    val previous = content.series.filter { it.previous }.take(if (current.size == 1) 1 else 0)
    val count = maxOf(content.labels.size, current.maxOfOrNull { it.values.size } ?: 0)
    if (count == 0) return
    var selected by remember(content) { mutableStateOf<Int?>(null) }

    Column(modifier) {
        val shown = selected
        val summary = if (shown == null) null else Format.axisLabel(content.labels.getOrElse(shown) { "" })
        if (current.size > 1 || previous.isNotEmpty() || summary != null) {
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
                if (summary != null) Text(summary, style = MaterialTheme.typography.labelMedium)
                current.forEachIndexed { index, series ->
                    val name = if (previous.isNotEmpty()) "Current" else series.name
                    LegendItem(colors.series[index], if (shown == null) name else "$name ${content.format.format(series.values.getOrElse(shown) { 0.0 })}")
                }
                previous.forEach { series ->
                    LegendItem(colors.muted, if (shown == null) "Previous" else "Previous ${content.format.format(series.values.getOrElse(shown) { 0.0 })}")
                }
            }
        }
        val grid = MaterialTheme.colorScheme.outlineVariant
        val surface = MaterialTheme.colorScheme.surfaceContainer
        val axis = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        val measurer = rememberTextMeasurer()
        val stacked = content.style == Style.BAR
        val highest: Double
        val lowest: Double
        if (stacked) {
            highest = (0 until count).maxOf { i -> current.sumOf { (it.values.getOrNull(i) ?: 0.0).coerceAtLeast(0.0) } }
            lowest = (0 until count).minOf { i -> current.sumOf { (it.values.getOrNull(i) ?: 0.0).coerceAtMost(0.0) } }
        } else {
            val all = (current + previous).flatMap { it.values }
            highest = all.maxOrNull() ?: 0.0
            lowest = all.minOrNull() ?: 0.0
        }
        val ticks = remember(highest, lowest) { niceTicks(lowest, highest) }
        val description = current.joinToString { "${it.name}, latest ${content.format.format(it.values.lastOrNull() ?: 0.0)}" }

        Canvas(
            Modifier.fillMaxWidth().height(height).semantics { contentDescription = "Chart. $description" }
                .pointerInput(content) {
                    val gutter = 44.dp.toPx()
                    fun indexAt(x: Float): Int {
                        val plot = size.width - gutter
                        val fraction = ((x - gutter) / plot).coerceIn(0f, 1f)
                        return if (stacked) (fraction * count).toInt().coerceAtMost(count - 1) else (fraction * (count - 1)).roundToInt()
                    }
                    // Sideways drags read the chart, up and down drags still scroll the page.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (drag != null) {
                            selected = indexAt(drag.position.x)
                            horizontalDrag(drag.id) { change ->
                                selected = indexAt(change.position.x)
                                change.consume()
                            }
                        }
                    }
                }
                .pointerInput(content) {
                    val gutter = 44.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                        val fraction = ((up.position.x - gutter) / (size.width - gutter)).coerceIn(0f, 1f)
                        val index = if (stacked) (fraction * count).toInt().coerceAtMost(count - 1) else (fraction * (count - 1)).roundToInt()
                        selected = if (selected == index) null else index
                    }
                },
        ) {
            val gutter = 44.dp.toPx()
            val bottom = 22.dp.toPx()
            val top = 8.dp.toPx()
            val plotHeight = size.height - bottom - top
            val plotWidth = size.width - gutter
            fun y(value: Double) = (top + plotHeight * (1 - (value - ticks.first()) / (ticks.last() - ticks.first()))).toFloat()
            val slot = plotWidth / count
            fun x(index: Int) = if (stacked) gutter + slot * (index + 0.5f) else if (count == 1) gutter + plotWidth / 2 else gutter + 5.dp.toPx() + (plotWidth - 10.dp.toPx()) * index / (count - 1)

            ticks.forEach { tick ->
                drawLine(grid, Offset(gutter, y(tick)), Offset(size.width, y(tick)), 1.dp.toPx())
                val label = measurer.measure(content.format.format(tick), axis, maxLines = 1)
                drawText(label, topLeft = Offset((gutter - 8.dp.toPx() - label.size.width).coerceAtLeast(0f), y(tick) - label.size.height / 2f))
            }
            val spots = if (count <= 2) (0 until count).toList() else listOf(0, count / 2, count - 1)
            spots.forEach { index ->
                val label = measurer.measure(Format.axisLabel(content.labels.getOrElse(index) { "" }), axis, maxLines = 1)
                val left = (x(index) - label.size.width / 2f).coerceIn(gutter, (size.width - label.size.width).coerceAtLeast(gutter))
                drawText(label, topLeft = Offset(left, size.height - label.size.height))
            }
            shown?.let { drawLine(axis.color, Offset(x(it), top), Offset(x(it), top + plotHeight), 1.dp.toPx()) }

            if (stacked) {
                val width = (slot * 0.68f).coerceAtMost(24.dp.toPx())
                val gap = 2.dp.toPx()
                for (index in 0 until count) {
                    var up = 0.0
                    var down = 0.0
                    val dim = if (shown != null && shown != index) 0.45f else 1f
                    val positives = current.count { (it.values.getOrNull(index) ?: 0.0) > 0 }
                    val negatives = current.count { (it.values.getOrNull(index) ?: 0.0) < 0 }
                    var seenUp = 0
                    var seenDown = 0
                    current.forEachIndexed { s, series ->
                        val value = series.values.getOrNull(index) ?: 0.0
                        if (value == 0.0) return@forEachIndexed
                        val from = if (value > 0) up else down
                        val rect = if (value > 0) Rect(x(index) - width / 2, y(from + value), x(index) + width / 2, y(from) - if (from > 0) gap else 0f)
                        else Rect(x(index) - width / 2, y(from) + if (from < 0) gap else gap / 2, x(index) + width / 2, y(from + value))
                        if (value > 0) { up += value; seenUp++ } else { down += value; seenDown++ }
                        val round = CornerRadius(minOf(4.dp.toPx(), width / 2, rect.height.coerceAtLeast(0f)))
                        val capTop = value > 0 && seenUp == positives
                        val capBottom = value < 0 && seenDown == negatives
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    rect,
                                    topLeft = if (capTop) round else CornerRadius.Zero, topRight = if (capTop) round else CornerRadius.Zero,
                                    bottomRight = if (capBottom) round else CornerRadius.Zero, bottomLeft = if (capBottom) round else CornerRadius.Zero,
                                ),
                            )
                        }
                        if (rect.height > 0) drawPath(path, colors.series[s].copy(alpha = dim))
                    }
                }
            } else {
                fun path(series: Series) = Path().apply {
                    series.values.forEachIndexed { index, value -> if (index == 0) moveTo(x(index), y(value)) else lineTo(x(index), y(value)) }
                }
                val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                previous.forEach { drawPath(path(it), colors.muted, style = stroke) }
                current.forEachIndexed { index, series ->
                    if (series.values.isEmpty()) return@forEachIndexed
                    if (content.style == Style.AREA || current.size == 1) {
                        val fill = path(series).apply {
                            lineTo(x(series.values.lastIndex), y(0.0))
                            lineTo(x(0), y(0.0))
                            close()
                        }
                        drawPath(fill, colors.series[index].copy(alpha = 0.10f))
                    }
                    drawPath(path(series), colors.series[index], style = stroke)
                    val dot = shown ?: series.values.lastIndex
                    series.values.getOrNull(dot)?.let { value ->
                        drawCircle(surface, 6.dp.toPx(), Offset(x(dot), y(value)))
                        drawCircle(colors.series[index], 4.dp.toPx(), Offset(x(dot), y(value)))
                    }
                }
            }
        }
        val hidden = content.series.count { !it.previous } - current.size
        if (hidden > 0) Text("$hidden smaller series are in the table", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val top = values.maxOrNull()?.takeIf { it > 0 } ?: return@Canvas
        val slot = size.width / values.size
        values.forEachIndexed { index, value ->
            val height = maxOf(1.5.dp.toPx(), (size.height * value / top).toFloat())
            drawRoundRect(color, Offset(slot * index, size.height - height), Size(maxOf(1f, slot - 1.5.dp.toPx()), height), CornerRadius(1.dp.toPx()))
        }
    }
}

@Composable
fun RankedBars(items: List<Pair<String, Double>>, format: ValueFormat = ValueFormat(), limit: Int = 8) {
    val top = items.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.take(limit).forEach { (name, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(format.format(value), style = MaterialTheme.typography.labelLarge)
                }
                Bar((value / top).toFloat(), 6.dp)
            }
        }
        if (items.size > limit) Text("${items.size - limit} more", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bar(fraction: Float, height: Dp) {
    val color = MaterialTheme.chart.series[0]
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val round = CornerRadius(4.dp.toPx())
        drawRoundRect(track, cornerRadius = round)
        val width = size.width * fraction.coerceIn(0f, 1f)
        if (width > 0) drawRoundRect(color, size = Size(maxOf(width, 3.dp.toPx()), size.height), cornerRadius = round)
    }
}

@Composable
fun FunnelChart(funnel: InsightContent.Funnel) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        funnel.groups.take(5).forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (group.name != null) Text(group.name, style = MaterialTheme.typography.titleSmall)
                val first = group.steps.firstOrNull()?.count ?: 0.0
                group.steps.forEachIndexed { index, step ->
                    val share = if (first > 0) step.count / first else 0.0
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("${index + 1}. ${step.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Format.percent(share * 100), style = MaterialTheme.typography.labelLarge)
                        }
                        Bar(share.toFloat(), 14.dp)
                        val before = group.steps.getOrNull(index - 1)?.count
                        val dropped = if (before != null) ", ${Format.compact(before - step.count)} dropped off" else ""
                        val time = step.averageSeconds?.let { ", ${Format.duration(it)} on average" }.orEmpty()
                        Text("${Format.compact(step.count)} people$dropped$time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun RetentionGrid(retention: InsightContent.Retention, maxRows: Int = Int.MAX_VALUE) {
    val low = MaterialTheme.colorScheme.surfaceContainerHigh
    val high = MaterialTheme.chart.sequential
    val header = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val cohorts = retention.cohorts.takeLast(maxRows)
    Row {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Started", Modifier.height(24.dp).width(56.dp), style = header)
            cohorts.forEach { Box(Modifier.height(34.dp).width(56.dp), Alignment.CenterStart) { Text(it.label, style = MaterialTheme.typography.labelMedium) } }
        }
        Column(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("People", Modifier.width(52.dp).height(24.dp), style = header, textAlign = TextAlign.Center)
                retention.columns.forEach { Text(it, Modifier.width(52.dp), style = header, textAlign = TextAlign.Center, maxLines = 1) }
            }
            cohorts.forEach { cohort ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.width(52.dp).height(34.dp), Alignment.Center) { Text(Format.compact(cohort.size), style = MaterialTheme.typography.labelMedium) }
                    cohort.values.forEach { value ->
                        val share = if (cohort.size > 0) value / cohort.size else 0.0
                        val cell = lerp(low, high, share.toFloat().coerceIn(0f, 1f).pow(0.7f))
                        Box(Modifier.width(52.dp).height(34.dp).background(cell, RoundedCornerShape(4.dp)), Alignment.Center) {
                            val ink = if (share > 0.33) Color.White else MaterialTheme.colorScheme.onSurface
                            Text(Format.percent(share * 100), style = MaterialTheme.typography.labelSmall, color = ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DataTable(table: InsightContent.Table, maxRows: Int = 200) {
    val head: TextStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val rows = table.rows.take(maxRows)
    // Wide enough for the longest cell, within reason.
    val widths = remember(table) {
        table.columns.mapIndexed { index, name ->
            (maxOf(name.length, rows.maxOfOrNull { it.getOrElse(index) { "" }.length } ?: 0) * 8 + 24).coerceIn(72, 220).dp
        }
    }
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.padding(vertical = 8.dp)) { table.columns.forEachIndexed { index, name -> Cell(name, widths[index], head) } }
        rows.forEach { row ->
            HorizontalDivider(Modifier.width(widths.fold(0.dp) { sum, width -> sum + width }), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.padding(vertical = 10.dp)) { table.columns.indices.forEach { Cell(row.getOrElse(it) { "" }, widths[it], MaterialTheme.typography.bodyMedium) } }
        }
        if (table.rows.size > rows.size) Text("${table.rows.size - rows.size} more rows", Modifier.padding(vertical = 8.dp), style = head)
    }
}

@Composable
private fun Cell(text: String, width: Dp, style: TextStyle) {
    Text(text, Modifier.width(width).padding(end = 12.dp), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The numbers behind any chart. */
fun InsightContent.asTable(): InsightContent.Table? = when (this) {
    is InsightContent.TimeSeries -> InsightContent.Table(
        listOf("Date") + series.map { if (it.previous) "${it.name} (previous)" else it.name },
        labels.indices.reversed().map { index -> listOf(Format.axisLabel(labels[index])) + series.map { format.format(it.values.getOrElse(index) { 0.0 }) } },
    )
    is InsightContent.Ranked -> InsightContent.Table(listOf("Name", "Value"), items.map { listOf(it.first, format.format(it.second)) })
    is InsightContent.Funnel -> InsightContent.Table(
        listOf("Step", "People") + if (groups.size > 1) listOf("Group") else emptyList(),
        groups.flatMap { group -> group.steps.map { listOf(it.name, Format.compact(it.count), group.name.orEmpty()) } },
    )
    is InsightContent.Retention -> InsightContent.Table(listOf("Started") + columns, cohorts.map { cohort -> listOf(cohort.label) + cohort.values.map(Format::compact) })
    else -> null
}
