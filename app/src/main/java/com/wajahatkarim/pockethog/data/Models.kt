package com.wajahatkarim.pockethog.data

import com.wajahatkarim.pockethog.net.bool
import com.wajahatkarim.pockethog.net.get
import com.wajahatkarim.pockethog.net.list
import com.wajahatkarim.pockethog.net.long
import com.wajahatkarim.pockethog.net.num
import com.wajahatkarim.pockethog.net.number
import com.wajahatkarim.pockethog.net.obj
import com.wajahatkarim.pockethog.net.str
import com.wajahatkarim.pockethog.net.text
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class Project(val id: Long, val name: String, val organization: String)

data class Account(val email: String, val currentProjectId: Long?, val projects: List<Project>)

data class DashboardSummary(val id: Long, val name: String, val description: String, val pinned: Boolean) {
    companion object {
        fun parse(json: JsonElement) = DashboardSummary(
            id = json.long("id"),
            name = json.str("name").orIfBlank("Untitled dashboard"),
            description = json.str("description").orEmpty(),
            pinned = json.bool("pinned"),
        )
    }
}

data class DashboardTile(val id: Long, val insight: Insight?, val text: String?)

data class Dashboard(val summary: DashboardSummary, val tiles: List<DashboardTile>) {
    companion object {
        fun parse(json: JsonElement) = Dashboard(
            summary = DashboardSummary.parse(json),
            tiles = json.list("tiles")
                .filterNot { it.bool("deleted") }
                .sortedWith(compareBy({ it["layouts"]["sm"].num("y") ?: 0.0 }, { it["layouts"]["sm"].num("x") ?: 0.0 }))
                .map { tile ->
                    DashboardTile(
                        id = tile.long("id"),
                        insight = tile["insight"]?.let(Insight::parse),
                        text = tile["text"].str("body"),
                    )
                }
                .filter { it.insight != null || !it.text.isNullOrBlank() },
        )
    }
}

data class Insight(
    val id: Long,
    val shortId: String,
    val name: String,
    val description: String,
    val kind: String,
    val content: InsightContent,
    val computedAt: Instant?,
) {
    companion object {
        fun parse(json: JsonElement): Insight {
            val query = json["query"]
            val source = query["source"] ?: query
            val kind = source.str("kind") ?: json["filters"].str("insight").orEmpty()
            return Insight(
                id = json.long("id"),
                shortId = json.str("short_id").orEmpty(),
                name = json.str("name").orIfBlank(json.str("derived_name").orIfBlank("Untitled insight")),
                description = json.str("description").orEmpty(),
                kind = kind.removeSuffix("Query").ifEmpty { "Insight" }.replace("HogQL", "SQL"),
                content = InsightParser.parse(query, json["result"], json.list("columns").mapNotNull { it.text() }),
                computedAt = parseInstant(json.str("last_refresh")),
            )
        }
    }
}

data class Recording(
    val id: String,
    val person: String,
    val distinctId: String,
    val startTime: Instant?,
    val endTime: Instant?,
    val durationSeconds: Long,
    val activeSeconds: Long,
    val clicks: Long,
    val keypresses: Long,
    val consoleErrors: Long,
    val startUrl: String,
    val mobile: Boolean,
    val ongoing: Boolean,
) {
    companion object {
        fun parse(json: JsonElement): Recording {
            val distinctId = json.str("distinct_id").orEmpty()
            return Recording(
                id = json.str("id").orEmpty(),
                person = json["person"]["properties"].str("email") ?: json.str("email")
                    ?: json["person"].str("name") ?: distinctId.orIfBlank("Anonymous"),
                distinctId = distinctId,
                startTime = parseInstant(json.str("start_time")),
                endTime = parseInstant(json.str("end_time")),
                durationSeconds = json.long("recording_duration"),
                activeSeconds = json.long("active_seconds"),
                clicks = json.long("click_count"),
                keypresses = json.long("keypress_count"),
                consoleErrors = json.long("console_error_count"),
                startUrl = json.str("start_url").orEmpty(),
                mobile = json.str("snapshot_source") == "mobile",
                ongoing = json.bool("ongoing"),
            )
        }
    }
}

data class SessionEvent(val at: Instant, val event: String, val detail: String)

data class EventRow(
    val uuid: String,
    val event: String,
    val at: Instant?,
    val rawTimestamp: String,
    val person: String,
    val location: String,
    val platform: String,
)

data class PersonSummary(
    val id: String,
    val name: String,
    val distinctId: String,
    val createdAt: Instant?,
    val properties: JsonObject,
) {
    companion object {
        fun parse(json: JsonElement): PersonSummary {
            val properties = json["properties"].obj() ?: JsonObject(emptyMap())
            val distinctId = json.list("distinct_ids").firstOrNull().text().orEmpty()
            return PersonSummary(
                id = json.str("uuid") ?: json.str("id").orEmpty(),
                name = properties.str("email") ?: json.str("name").orIfBlank(distinctId.orIfBlank("Anonymous")),
                distinctId = distinctId,
                createdAt = parseInstant(json.str("created_at")),
                properties = properties,
            )
        }
    }
}

data class ErrorIssue(
    val id: String,
    val name: String,
    val description: String,
    val status: String,
    val firstSeen: Instant?,
    val lastSeen: Instant?,
    val library: String,
    val occurrences: Long,
    val users: Long,
    val sessions: Long,
    val volume: List<Double>,
) {
    companion object {
        fun parse(json: JsonElement): ErrorIssue {
            val totals = json["aggregations"]
            val buckets = totals.list("volume_buckets").map { it.num("value") ?: 0.0 }
            return ErrorIssue(
                id = json.str("id").orEmpty(),
                name = json.str("name").orIfBlank("Unknown error"),
                description = json.str("description").orEmpty(),
                status = json.str("status").orIfBlank("active"),
                firstSeen = parseInstant(json.str("first_seen")),
                lastSeen = parseInstant(json.str("last_seen")),
                library = json.str("library").orEmpty(),
                occurrences = totals.long("occurrences"),
                users = totals.long("users"),
                sessions = totals.long("sessions"),
                volume = buckets.ifEmpty { totals.list("volumeRange").map { it.number() ?: 0.0 } },
            )
        }
    }
}

data class StackFrame(val function: String, val source: String, val line: Long?, val inApp: Boolean)

data class ErrorOccurrence(
    val at: Instant?,
    val type: String,
    val message: String,
    val frames: List<StackFrame>,
    val sessionId: String?,
    val platform: String,
) {
    companion object {
        fun parse(json: JsonElement): ErrorOccurrence {
            val properties = json["properties"]
            val exception = properties.list("\$exception_list").firstOrNull()
            return ErrorOccurrence(
                at = parseInstant(json.str("timestamp")),
                type = exception.str("type").orEmpty(),
                message = exception.str("value").orEmpty(),
                // PostHog lists the failing frame last, people read it first.
                frames = exception["stacktrace"].list("frames").reversed().map { frame ->
                    StackFrame(
                        function = frame.str("resolved_name") ?: frame.str("mangled_name")
                            ?: frame.str("function") ?: "?",
                        source = frame.str("source").orEmpty(),
                        line = frame.num("line")?.toLong(),
                        inApp = frame.bool("in_app"),
                    )
                },
                sessionId = properties.str("\$session_id"),
                platform = listOfNotNull(properties.str("\$browser"), properties.str("\$os")).joinToString(" · "),
            )
        }
    }
}

data class FeatureFlag(
    val id: Long,
    val key: String,
    val name: String,
    val active: Boolean,
    val createdAt: Instant?,
    val variants: List<Variant>,
    val groups: List<Group>,
) {
    data class Variant(val key: String, val rollout: Double)
    data class Group(val rollout: Double?, val conditions: List<String>)

    companion object {
        fun parse(json: JsonElement) = FeatureFlag(
            id = json.long("id"),
            key = json.str("key").orEmpty(),
            name = json.str("name").orEmpty(),
            active = json.bool("active"),
            createdAt = parseInstant(json.str("created_at")),
            variants = json["filters"]["multivariate"].list("variants").map {
                Variant(it.str("key").orEmpty(), it.num("rollout_percentage") ?: 0.0)
            },
            groups = json["filters"].list("groups").map { group ->
                Group(
                    rollout = group.num("rollout_percentage"),
                    conditions = group.list("properties").map { property ->
                        val value = property["value"]
                        val shown = value.text() ?: value?.toString().orEmpty().trim('[', ']').replace("\"", "")
                        val operator = property.str("operator").orIfBlank("exact").replace('_', ' ')
                        "${property.str("key").orEmpty()} $operator $shown"
                    },
                )
            },
        )
    }
}

data class WebMetric(val key: String, val kind: String, val value: Double?, val changePercent: Double?, val increaseIsBad: Boolean)

data class Delta(val current: Double, val previous: Double) {
    val percent: Double? get() = if (previous == 0.0) null else (current - previous) / previous * 100
}

data class DailyStat(val day: LocalDate, val events: Double, val users: Double, val sessions: Double)

data class TopEvent(val event: String, val count: Double, val users: Double)

data class Totals(val events: Delta, val users: Delta, val sessions: Delta)

fun String?.orIfBlank(fallback: String): String = if (isNullOrBlank()) fallback else this

/** PostHog sends ISO times with an offset, with `Z`, or bare in the project's time zone from SQL. */
fun parseInstant(text: String?): Instant? {
    if (text.isNullOrBlank()) return null
    val iso = text.trim().replace(' ', 'T')
    return runCatching { OffsetDateTime.parse(iso).toInstant() }
        .recoverCatching { LocalDateTime.parse(iso).toInstant(ZoneOffset.UTC) }
        .recoverCatching { LocalDate.parse(iso.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC) }
        .getOrNull()
}
