package com.wajahatkarim.pockethog.data

import com.wajahatkarim.pockethog.net.ApiException
import com.wajahatkarim.pockethog.net.ApiRequest
import com.wajahatkarim.pockethog.net.ResponseCache
import com.wajahatkarim.pockethog.net.Transport
import com.wajahatkarim.pockethog.net.arr
import com.wajahatkarim.pockethog.net.bool
import com.wajahatkarim.pockethog.net.get
import com.wajahatkarim.pockethog.net.list
import com.wajahatkarim.pockethog.net.long
import com.wajahatkarim.pockethog.net.num
import com.wajahatkarim.pockethog.net.number
import com.wajahatkarim.pockethog.net.obj
import com.wajahatkarim.pockethog.net.str
import com.wajahatkarim.pockethog.net.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** [refreshing] is true when a newer copy is on its way. */
data class Fetched<T>(val value: T, val at: Long, val refreshing: Boolean = false)

data class Page<T>(val items: List<T>, val next: String?)

data class RecordingFilter(
    val dateFrom: String = "-7d",
    val order: Order = Order.NEWEST,
    val minimumSeconds: Int = 0,
    val personId: String? = null,
) {
    enum class Order(val field: String, val label: String) {
        NEWEST("start_time", "Newest"),
        ACTIVITY("activity_score", "Most active"),
        LONGEST("duration", "Longest"),
        ERRORS("console_error_count", "Most errors"),
    }
}

enum class IssueSort(val field: String, val label: String) {
    OCCURRENCES("occurrences", "Occurrences"),
    USERS("users", "Users"),
    LAST_SEEN("last_seen", "Last seen"),
}

enum class WebBreakdown(val field: String, val label: String) {
    PAGE("Page", "Pages"),
    REFERRER("InitialReferringDomain", "Referrers"),
    COUNTRY("Country", "Countries"),
    DEVICE("DeviceType", "Devices"),
    BROWSER("Browser", "Browsers"),
}

data class SnapshotSource(val startTs: Long, val endTs: Long)

class QueryFailed(message: String) : Exception(message)

/**
 * Every read the app makes. Each call has a time to live: inside it the saved copy is used and PostHog is not asked.
 * After it the saved copy shows first while a new one loads.
 */
class PostHogRepository(
    val session: Session,
    private val transport: Transport,
    private val cache: ResponseCache?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private fun project(path: String) = "/api/projects/${session.projectId}/$path"

    private fun <T> load(request: ApiRequest, ttl: Duration, force: Boolean, parse: (JsonElement) -> T): Flow<Fetched<T>> = flow<Fetched<T>> {
        val key = "${session.host}|$request"
        cache?.get(key)?.let { entry ->
            // A saved copy that no longer parses is simply fetched again.
            val value = runCatching { parse(Json.parseToJsonElement(entry.body)) }.getOrElse { return@let }
            val age = now() - entry.savedAt
            // Pulling to refresh again and again within a few seconds does not reach PostHog.
            val fresh = age < if (force) MIN_REFRESH_GAP.inWholeMilliseconds else ttl.inWholeMilliseconds
            emit(Fetched(value, entry.savedAt, refreshing = !fresh))
            if (fresh) return@flow
        }
        val body = transport.execute(request)
        val json = Json.parseToJsonElement(body)
        json["query_status"]?.takeIf { it.bool("error") }?.let {
            throw QueryFailed(it.str("error_message") ?: "PostHog could not run this query")
        }
        val value = parse(json)
        cache?.put(key, body)
        emit(Fetched(value, now()))
    }.flowOn(Dispatchers.IO)

    private fun hogql(sql: String, values: JsonObjectBuilder.() -> Unit = {}) = query {
        put("kind", "HogQLQuery")
        put("query", sql.trimIndent().replace(Regex("\\s+"), " "))
        // User input only ever travels here, never inside the SQL text.
        putJsonObject("values", values)
    }

    private fun query(query: JsonObjectBuilder.() -> Unit) = ApiRequest(
        path = project("query/"),
        body = buildJsonObject {
            putJsonObject("query", query)
            put("refresh", "blocking")
        },
    )

    private fun <T> page(json: JsonElement, offset: Int, parse: (JsonElement) -> T): Page<T> {
        val items = json.list("results")
        return Page(items.map(parse), if (json["next"] != null) "${offset + items.size}" else null)
    }

    // region Overview

    fun daily(days: Int, force: Boolean): Flow<Fetched<List<DailyStat>>> = load(
        hogql(
            """
            SELECT toDate(timestamp) AS day, count() AS events, uniq(person_id) AS users, uniq(properties.${'$'}session_id) AS sessions
            FROM events WHERE timestamp >= today() - INTERVAL ${days - 1} DAY AND timestamp <= now()
            GROUP BY day ORDER BY day LIMIT 100
            """,
        ),
        15.minutes, force,
    ) { json ->
        val byDay = json.list("results").associate { row ->
            val cells = row.arr()
            val day = LocalDate.parse(cells[0].text()!!.take(10))
            day to DailyStat(day, cells[1].number() ?: 0.0, cells[2].number() ?: 0.0, cells[3].number() ?: 0.0)
        }
        val last = byDay.keys.maxOrNull() ?: LocalDate.now()
        // Days without events are missing from the SQL result, but the chart must show them as zero.
        (days - 1L downTo 0L).map { last.minusDays(it) }.map { byDay[it] ?: DailyStat(it, 0.0, 0.0, 0.0) }
    }

    /** Totals for the last [days] days next to the [days] before. Unique users cannot be summed from daily numbers. */
    fun totals(days: Int, force: Boolean): Flow<Fetched<Totals>> = load(
        hogql(
            """
            SELECT countIf(timestamp >= now() - INTERVAL $days DAY), countIf(timestamp < now() - INTERVAL $days DAY),
                   uniqIf(person_id, timestamp >= now() - INTERVAL $days DAY), uniqIf(person_id, timestamp < now() - INTERVAL $days DAY),
                   uniqIf(properties.${'$'}session_id, timestamp >= now() - INTERVAL $days DAY), uniqIf(properties.${'$'}session_id, timestamp < now() - INTERVAL $days DAY)
            FROM events WHERE timestamp >= now() - INTERVAL ${days * 2} DAY AND timestamp <= now()
            """,
        ),
        15.minutes, force,
    ) { json ->
        val cells = json.list("results").firstOrNull().arr().map { it.number() ?: 0.0 }
        fun delta(index: Int) = Delta(cells.getOrElse(index) { 0.0 }, cells.getOrElse(index + 1) { 0.0 })
        Totals(events = delta(0), users = delta(2), sessions = delta(4))
    }

    fun topEvents(days: Int, force: Boolean): Flow<Fetched<List<TopEvent>>> = load(
        hogql(
            """
            SELECT event, count() AS total, uniq(person_id) FROM events
            WHERE timestamp >= now() - INTERVAL $days DAY AND timestamp <= now()
            GROUP BY event ORDER BY total DESC LIMIT 8
            """,
        ),
        15.minutes, force,
    ) { json ->
        json.list("results").map { row ->
            val cells = row.arr()
            TopEvent(cells[0].text().orEmpty(), cells[1].number() ?: 0.0, cells[2].number() ?: 0.0)
        }
    }

    // endregion
    // region Dashboards and insights

    fun dashboards(cursor: String?, search: String, force: Boolean): Flow<Fetched<Page<DashboardSummary>>> {
        val offset = cursor?.toInt() ?: 0
        val query = buildMap {
            put("limit", "$PAGE")
            put("offset", "$offset")
            if (search.isNotBlank()) put("search", search.trim())
        }
        return load(ApiRequest(project("dashboards/"), query), 10.minutes, force) { page(it, offset, DashboardSummary::parse) }
    }

    /** Cached tiles only, so opening a dashboard never makes PostHog compute twenty insights at once. */
    fun dashboard(id: Long, force: Boolean): Flow<Fetched<Dashboard>> =
        load(ApiRequest(project("dashboards/$id/"), mapOf("refresh" to "force_cache")), 10.minutes, force, Dashboard::parse)

    fun insights(cursor: String?, search: String, force: Boolean): Flow<Fetched<Page<Insight>>> {
        val offset = cursor?.toInt() ?: 0
        val query = buildMap {
            put("basic", "true")
            put("saved", "true")
            put("order", "-last_modified_at")
            put("limit", "$PAGE")
            put("offset", "$offset")
            if (search.isNotBlank()) put("search", search.trim())
        }
        return load(ApiRequest(project("insights/"), query), 10.minutes, force) { page(it, offset, Insight::parse) }
    }

    /** `blocking` lets PostHog answer from its own cache and compute only when that is out of date. */
    fun insight(id: Long, dateFrom: String?, dashboardId: Long?, force: Boolean): Flow<Fetched<Insight>> {
        val query = buildMap {
            put("refresh", "blocking")
            dashboardId?.let { put("from_dashboard", "$it") }
            dateFrom?.let { put("filters_override", buildJsonObject { put("date_from", it) }.toString()) }
        }
        return load(ApiRequest(project("insights/$id/"), query), 10.minutes, force, Insight::parse)
    }

    // endregion
    // region Session replay

    fun recordings(filter: RecordingFilter, cursor: String?, force: Boolean): Flow<Fetched<Page<Recording>>> {
        val query = buildMap {
            put("limit", "20")
            put("date_from", filter.dateFrom)
            put("order", filter.order.field)
            put("order_direction", "DESC")
            cursor?.let { put("after", it) }
            filter.personId?.let { put("person_uuid", it) }
            if (filter.minimumSeconds > 0) {
                put(
                    "having_predicates",
                    buildJsonArray {
                        addJsonObject {
                            put("type", "recording")
                            put("key", "duration")
                            put("operator", "gt")
                            put("value", filter.minimumSeconds)
                        }
                    }.toString(),
                )
            }
        }
        return load(ApiRequest(project("session_recordings/"), query), 5.minutes, force) { json ->
            Page(json.list("results").map(Recording::parse), json.str("next_cursor").takeIf { json.bool("has_next") })
        }
    }

    fun recording(id: String): Flow<Fetched<Recording>> =
        load(ApiRequest(project("session_recordings/$id/")), 60.minutes, false, Recording::parse)

    suspend fun snapshotSources(id: String): List<SnapshotSource> {
        val json = Json.parseToJsonElement(transport.execute(ApiRequest(project("session_recordings/$id/snapshots/"))))
        return json.list("sources").map { source ->
            val start = parseInstant(source.str("start_timestamp"))
            val end = parseInstant(source.str("end_timestamp"))
            if (source.str("source") != "blob_v2" || start == null || end == null) {
                throw QueryFailed("This recording uses an old format that PocketHog can't play")
            }
            source.long("blob_key") to SnapshotSource(start.toEpochMilli(), end.toEpochMilli())
        }.sortedBy { it.first }.map { it.second }
    }

    /** JSON lines for blocks [from] to [to], both included. */
    suspend fun snapshotBlocks(id: String, from: Int, to: Int): String = transport.execute(
        ApiRequest(
            project("session_recordings/$id/snapshots/"),
            mapOf("source" to "blob_v2", "start_blob_key" to "$from", "end_blob_key" to "$to"),
        ),
    )

    fun sessionEvents(recording: Recording): Flow<Fetched<List<SessionEvent>>> = load(
        hogql(
            """
            SELECT timestamp, event, properties.${'$'}screen_name, properties.${'$'}pathname, properties.${'$'}exception_values
            FROM events WHERE properties.${'$'}session_id = {session}
              AND timestamp >= toDateTime({from}) AND timestamp <= toDateTime({to})
              AND event NOT IN ('${'$'}pageleave', '${'$'}feature_flag_called', '${'$'}web_vitals', '${'$'}set')
            ORDER BY timestamp ASC LIMIT 300
            """,
        ) {
            put("session", recording.id)
            put("from", (recording.startTime ?: Instant.EPOCH).minusSeconds(60).toString())
            put("to", (recording.endTime ?: Instant.now()).plusSeconds(60).toString())
        },
        60.minutes, false,
    ) { json ->
        json.list("results").mapNotNull { row ->
            val cells = row.arr()
            SessionEvent(
                at = parseInstant(cells[0].text()) ?: return@mapNotNull null,
                event = cells[1].text().orEmpty(),
                detail = listOf(4, 2, 3).firstNotNullOfOrNull { index ->
                    cells.getOrNull(index).text()?.trim('[', ']', '"')?.takeIf { it.isNotBlank() }
                }.orEmpty(),
            )
        }
    }

    // endregion
    // region Events and people

    fun events(search: String, personId: String?, before: String?, force: Boolean): Flow<Fetched<Page<EventRow>>> = load(
        hogql(
            """
            SELECT uuid, event, timestamp, coalesce(person.properties.email, person.properties.name, distinct_id),
                   coalesce(properties.${'$'}screen_name, properties.${'$'}pathname, ''), coalesce(properties.${'$'}os, properties.${'$'}lib, '')
            FROM events
            WHERE timestamp >= now() - INTERVAL 7 DAY AND timestamp <= now()
              ${if (before != null) "AND timestamp < toDateTime({before})" else ""}
              ${if (search.isNotBlank()) "AND event ILIKE {search}" else ""}
              ${if (personId != null) "AND person_id = {person}" else ""}
            ORDER BY timestamp DESC LIMIT $EVENT_PAGE
            """,
        ) {
            before?.let { put("before", it) }
            if (search.isNotBlank()) put("search", "%${search.trim()}%")
            personId?.let { put("person", it) }
        },
        1.minutes, force,
    ) { json ->
        val items = json.list("results").map { row ->
            val cells = row.arr()
            val at = parseInstant(cells[2].text())
            EventRow(
                uuid = cells[0].text().orEmpty(),
                event = cells[1].text().orEmpty(),
                at = at,
                rawTimestamp = at?.toString().orEmpty(),
                person = Format.person(cells[3].text().orEmpty()),
                location = cells[4].text().orEmpty(),
                platform = cells[5].text().orEmpty(),
            )
        }
        Page(items, items.lastOrNull()?.rawTimestamp?.takeIf { items.size == EVENT_PAGE && it.isNotEmpty() })
    }

    /** An event never changes, so its properties are asked for once. */
    fun eventProperties(uuid: String, at: String): Flow<Fetched<JsonObject>> = load(
        hogql(
            """
            SELECT properties FROM events
            WHERE uuid = {uuid} AND timestamp >= toDateTime({from}) AND timestamp <= toDateTime({to}) LIMIT 1
            """,
        ) {
            val instant = parseInstant(at) ?: Instant.now()
            put("uuid", uuid)
            put("from", instant.minusSeconds(60).toString())
            put("to", instant.plusSeconds(60).toString())
        },
        7.days, false,
    ) { json ->
        val cell = json.list("results").firstOrNull().arr().firstOrNull()
        cell.obj() ?: cell.text()?.let { Json.parseToJsonElement(it).obj() } ?: JsonObject(emptyMap())
    }

    fun persons(cursor: String?, search: String, force: Boolean): Flow<Fetched<Page<PersonSummary>>> {
        val offset = cursor?.toInt() ?: 0
        val query = buildMap {
            put("limit", "$PAGE")
            put("offset", "$offset")
            if (search.isNotBlank()) put("search", search.trim())
        }
        return load(ApiRequest(project("persons/"), query), 5.minutes, force) { page(it, offset, PersonSummary::parse) }
    }

    fun person(id: String): Flow<Fetched<PersonSummary>> =
        load(ApiRequest(project("persons/$id/")), 5.minutes, false, PersonSummary::parse)

    // endregion
    // region Errors, flags, web analytics

    fun issues(dateFrom: String, sort: IssueSort, cursor: String?, force: Boolean): Flow<Fetched<Page<ErrorIssue>>> {
        val request = ApiRequest(
            path = project("error_tracking/query/issues/"),
            body = buildJsonObject {
                putJsonObject("dateRange") { put("date_from", dateFrom) }
                put("status", "active")
                put("orderBy", sort.field)
                put("orderDirection", "DESC")
                put("limit", 20)
                put("offset", cursor?.toInt() ?: 0)
                put("volumeResolution", 24)
            },
        )
        return load(request, 5.minutes, force) { json ->
            Page(json.list("results").map(ErrorIssue::parse), json.str("nextOffset").takeIf { json.bool("hasMore") })
        }
    }

    fun issueOccurrences(issueId: String, dateFrom: String, force: Boolean): Flow<Fetched<List<ErrorOccurrence>>> {
        val request = ApiRequest(
            path = project("error_tracking/query/issue_events/"),
            body = buildJsonObject {
                put("issueId", issueId)
                putJsonObject("dateRange") { put("date_from", dateFrom) }
                put("limit", 10)
                putJsonArray("include") {
                    listOf("exception", "stacktrace", "environment", "correlation").forEach { add(JsonPrimitive(it)) }
                }
            },
        )
        return load(request, 5.minutes, force) { json -> json.list("results").map(ErrorOccurrence::parse) }
    }

    fun flags(cursor: String?, search: String, force: Boolean): Flow<Fetched<Page<FeatureFlag>>> {
        val offset = cursor?.toInt() ?: 0
        val query = buildMap {
            put("limit", "$PAGE")
            put("offset", "$offset")
            if (search.isNotBlank()) put("search", search.trim())
        }
        return load(ApiRequest(project("feature_flags/"), query), 10.minutes, force) { page(it, offset, FeatureFlag::parse) }
    }

    fun webOverview(dateFrom: String, force: Boolean): Flow<Fetched<List<WebMetric>>> = load(
        query {
            put("kind", "WebOverviewQuery")
            putJsonArray("properties") {}
            putJsonObject("dateRange") { put("date_from", dateFrom) }
            putJsonObject("compareFilter") { put("compare", true) }
        },
        15.minutes, force,
    ) { json ->
        json.list("results").map {
            WebMetric(
                key = it.str("key").orEmpty(),
                kind = it.str("kind").orEmpty(),
                value = it.num("value"),
                changePercent = it.num("changeFromPreviousPct"),
                increaseIsBad = it.bool("isIncreaseBad"),
            )
        }
    }

    fun webBreakdown(breakdown: WebBreakdown, dateFrom: String, force: Boolean): Flow<Fetched<List<Pair<String, Double>>>> = load(
        query {
            put("kind", "WebStatsTableQuery")
            put("breakdownBy", breakdown.field)
            putJsonArray("properties") {}
            putJsonObject("dateRange") { put("date_from", dateFrom) }
            put("limit", 10)
        },
        15.minutes, force,
    ) { json ->
        json.list("results").map { row ->
            val cells = row.arr()
            // A cell is a number, or a pair of current and previous.
            val visitors = cells.getOrNull(1).let { it.number() ?: it.arr().firstOrNull().number() } ?: 0.0
            cells.firstOrNull().text().orIfBlank("None") to visitors
        }
    }

    // endregion

    companion object {
        private const val PAGE = 30
        private const val EVENT_PAGE = 50
        private val MIN_REFRESH_GAP = Duration.parse("10s")

        /** Checks a key and lists the projects it can open. */
        suspend fun account(transport: Transport): Account {
            val me = Json.parseToJsonElement(transport.execute(ApiRequest("/api/users/@me/")))
            val current = me["organization"]
            val projects = projects(current).toMutableList()
            for (organization in me.list("organizations")) {
                val id = organization.str("id") ?: continue
                if (id == current.str("id")) continue
                // A key can be limited to some organizations. Skip the ones it cannot open.
                try {
                    projects += projects(Json.parseToJsonElement(transport.execute(ApiRequest("/api/organizations/$id/"))))
                } catch (error: ApiException) {
                    if (error.status != 403 && error.status != 404) throw error
                }
            }
            return Account(me.str("email").orEmpty(), me["team"].num("id")?.toLong(), projects)
        }

        private fun projects(organization: JsonElement?): List<Project> = organization.list("teams").map {
            Project(it.long("id"), it.str("name").orIfBlank("Project"), organization.str("name").orEmpty())
        }
    }
}
