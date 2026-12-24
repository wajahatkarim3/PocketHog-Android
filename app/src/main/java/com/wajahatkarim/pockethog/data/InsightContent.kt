package com.wajahatkarim.pockethog.data

import com.wajahatkarim.pockethog.net.arr
import com.wajahatkarim.pockethog.net.bool
import com.wajahatkarim.pockethog.net.get
import com.wajahatkarim.pockethog.net.list
import com.wajahatkarim.pockethog.net.num
import com.wajahatkarim.pockethog.net.number
import com.wajahatkarim.pockethog.net.str
import com.wajahatkarim.pockethog.net.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

data class Series(val name: String, val values: List<Double>, val previous: Boolean = false)

data class FunnelStep(val name: String, val count: Double, val averageSeconds: Double?)

data class FunnelGroup(val name: String?, val steps: List<FunnelStep>)

data class Cohort(val label: String, val size: Double, val values: List<Double>)

/** What an insight shows, whatever PostHog query produced it. */
sealed interface InsightContent {
    /** PostHog has no computed result yet. */
    data object NotComputed : InsightContent
    data object Empty : InsightContent

    data class TimeSeries(
        val labels: List<String>,
        val series: List<Series>,
        val style: Style,
        val format: ValueFormat,
    ) : InsightContent {
        enum class Style { LINE, AREA, BAR }
    }

    data class Number(val value: Double, val previous: Double?, val label: String, val format: ValueFormat) : InsightContent
    data class Ranked(val items: List<Pair<String, Double>>, val format: ValueFormat) : InsightContent
    data class Funnel(val groups: List<FunnelGroup>) : InsightContent
    data class Retention(val columns: List<String>, val cohorts: List<Cohort>) : InsightContent
    data class Table(val columns: List<String>, val rows: List<List<String>>) : InsightContent
    data class Unsupported(val kind: String) : InsightContent
}

data class ValueFormat(val style: String = "numeric", val prefix: String = "", val suffix: String = "") {
    fun format(value: Double): String {
        val body = when (style) {
            "duration" -> Format.duration(value)
            "duration_ms" -> Format.duration(value / 1000)
            "percentage" -> Format.percent(value)
            "percentage_scaled" -> Format.percent(value * 100)
            else -> Format.compact(value)
        }
        return prefix + body + suffix
    }
}

object InsightParser {
    private val rankedDisplays = setOf("ActionsBarValue", "ActionsPie", "ActionsTable", "WorldMap", "RegionMap")
    private const val NULL_BREAKDOWN = "\$\$_posthog_breakdown_null_\$\$"
    private const val OTHER_BREAKDOWN = "\$\$_posthog_breakdown_other_\$\$"

    fun parse(query: JsonElement?, result: JsonElement?, columns: List<String>): InsightContent {
        val source = query["source"] ?: query
        val kind = source.str("kind").orEmpty()
        if (result == null) return InsightContent.NotComputed
        val rows = result.arr()
        if (rows.isEmpty()) return InsightContent.Empty
        return when (kind) {
            "FunnelsQuery" -> funnel(source, rows)
            "RetentionQuery" -> retention(rows)
            "PathsQuery" -> InsightContent.Table(
                listOf("From", "To", "Users"),
                rows.map { listOf(pathStep(it.str("source")), pathStep(it.str("target")), Format.compact(it.num("value") ?: 0.0)) },
            )
            "HogQLQuery" -> sql(query, rows, columns)
            "TrendsQuery", "StickinessQuery", "LifecycleQuery", "" -> trends(kind, source, rows)
            else -> if (columns.isNotEmpty()) table(rows, columns) else InsightContent.Unsupported(kind)
        }
    }

    private fun trends(kind: String, source: JsonElement?, rows: JsonArray): InsightContent {
        val filter = source["trendsFilter"] ?: source["stickinessFilter"]
        val display = filter.str("display") ?: "ActionsLineGraph"
        val format = ValueFormat(
            style = filter.str("aggregationAxisFormat") ?: "numeric",
            prefix = filter.str("aggregationAxisPrefix").orEmpty(),
            suffix = filter.str("aggregationAxisPostfix").orEmpty(),
        )
        fun isPrevious(row: JsonElement) = row.str("compare_label") == "previous"

        if (display == "BoldNumber") {
            val current = rows.firstOrNull { !isPrevious(it) } ?: rows.first()
            return InsightContent.Number(
                value = current.num("aggregated_value") ?: current.num("count") ?: 0.0,
                previous = rows.firstOrNull(::isPrevious)?.num("aggregated_value"),
                label = seriesName(current),
                format = format,
            )
        }
        val hasDays = rows.any { it.list("data").isNotEmpty() }
        if (display in rankedDisplays || !hasDays) {
            val items = rows.filterNot(::isPrevious)
                .map { seriesName(it) to (it.num("aggregated_value") ?: it.num("count") ?: 0.0) }
                .sortedByDescending { it.second }
            return if (items.all { it.second == 0.0 }) InsightContent.Empty else InsightContent.Ranked(items, format)
        }
        val lead = rows.firstOrNull { !isPrevious(it) } ?: rows.first()
        val labels = when (kind) {
            "StickinessQuery" -> lead.list("labels").mapNotNull { it.text() }
            else -> lead.list("days").mapNotNull { it.text() }.ifEmpty { lead.list("labels").mapNotNull { it.text() } }
        }
        val series = rows.map { row ->
            Series(
                name = if (kind == "LifecycleQuery") row.str("status").orEmpty().replaceFirstChar(Char::uppercase) else seriesName(row),
                values = row.list("data").map { it.number() ?: 0.0 },
                previous = isPrevious(row),
            )
        }
        val style = when {
            kind == "LifecycleQuery" || display.contains("Bar") -> InsightContent.TimeSeries.Style.BAR
            display == "ActionsAreaGraph" -> InsightContent.TimeSeries.Style.AREA
            else -> InsightContent.TimeSeries.Style.LINE
        }
        return InsightContent.TimeSeries(labels, series, style, format)
    }

    private fun seriesName(row: JsonElement): String {
        val breakdown = row["breakdown_value"]
        val shown = breakdown.text()
            ?: breakdown.arr().takeIf { it.isNotEmpty() }?.joinToString(" · ") { it.text().orEmpty() }
        return when {
            shown == null -> row["action"].str("custom_name") ?: row.str("custom_name")
                ?: Format.eventName(row.str("label").orIfBlank("Value"))
            shown == NULL_BREAKDOWN || shown.isBlank() -> "None"
            shown == OTHER_BREAKDOWN -> "Other"
            shown == "\$direct" -> "Direct"
            else -> shown
        }
    }

    private fun funnel(source: JsonElement?, rows: JsonArray): InsightContent {
        val viz = source["funnelsFilter"].str("funnelVizType")
        if (viz == "trends") {
            val lead = rows.first()
            return InsightContent.TimeSeries(
                labels = lead.list("days").mapNotNull { it.text() },
                series = rows.map { row -> Series(seriesName(row).takeUnless { it == "Value" } ?: "Conversion", row.list("data").map { it.number() ?: 0.0 }) },
                style = InsightContent.TimeSeries.Style.LINE,
                format = ValueFormat("percentage"),
            )
        }
        if (viz == "time_to_convert") return InsightContent.Unsupported("Time to convert funnel")
        val groups = if (rows.first() is JsonArray) rows.map { it.arr() } else listOf(rows)
        return InsightContent.Funnel(
            groups.map { steps ->
                val breakdown = steps.firstOrNull()["breakdown_value"]
                FunnelGroup(
                    name = breakdown.text() ?: breakdown.arr().joinToString(" · ") { it.text().orEmpty() }.ifBlank { null },
                    steps = steps.map {
                        FunnelStep(
                            name = it.str("custom_name").orIfBlank(Format.eventName(it.str("name").orIfBlank("Step"))),
                            count = it.num("count") ?: 0.0,
                            averageSeconds = it.num("average_conversion_time"),
                        )
                    },
                )
            },
        )
    }

    private fun retention(rows: JsonArray): InsightContent {
        val cohorts = rows.map { row ->
            val values = row.list("values").map { it.num("count") ?: 0.0 }
            Cohort(
                label = Format.day(row.str("date")) ?: row.str("label").orEmpty(),
                size = values.firstOrNull() ?: 0.0,
                values = values,
            )
        }
        if (cohorts.all { it.size == 0.0 }) return InsightContent.Empty
        val columns = rows.first().list("values").mapIndexed { index, value -> value.str("label") ?: "$index" }
        // PostHog pads young cohorts with zeros for periods that have not happened yet.
        val trimmed = cohorts.mapIndexed { index, cohort ->
            cohort.copy(values = cohort.values.take((cohorts.size - index).coerceAtLeast(1)))
        }
        return InsightContent.Retention(columns, trimmed)
    }

    private fun sql(query: JsonElement?, rows: JsonArray, columns: List<String>): InsightContent {
        val display = query.str("display").orEmpty()
        val first = rows.first().arr()
        if (display == "BoldNumber" && first.isNotEmpty()) {
            first[0].number()?.let { return InsightContent.Number(it, null, columns.firstOrNull().orEmpty(), ValueFormat()) }
        }
        val chartable = display.startsWith("Actions") && display != "ActionsTable" && first.size > 1 &&
            rows.all { row -> row.arr().drop(1).all { it.number() != null || it.text() == null } }
        if (chartable) {
            return InsightContent.TimeSeries(
                labels = rows.map { it.arr().firstOrNull().text().orEmpty() },
                series = (1 until first.size).map { column ->
                    Series(columns.getOrElse(column) { "Series $column" }, rows.map { it.arr().getOrNull(column).number() ?: 0.0 })
                },
                style = if (display.contains("Bar")) InsightContent.TimeSeries.Style.BAR else InsightContent.TimeSeries.Style.LINE,
                format = ValueFormat(),
            )
        }
        return table(rows, columns)
    }

    private fun table(rows: JsonArray, columns: List<String>): InsightContent.Table {
        val cells = rows.map { row ->
            if (row is JsonArray) row.map { it.text() ?: if (it is JsonArray || it is kotlinx.serialization.json.JsonObject) it.toString() else "–" }
            else listOf(row.toString())
        }
        val width = cells.maxOf { it.size }
        return InsightContent.Table(List(width) { columns.getOrElse(it) { index -> "Column ${index + 1}" } }, cells)
    }

    // Path steps arrive as "1_/pricing".
    private fun pathStep(step: String?): String = step.orEmpty().replace(Regex("^\\d+_"), "")
}
