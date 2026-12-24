package com.wajahatkarim.pockethog.demo

import com.wajahatkarim.pockethog.net.ApiRequest
import com.wajahatkarim.pockethog.net.Transport
import com.wajahatkarim.pockethog.net.get
import com.wajahatkarim.pockethog.net.str
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Made-up data for a made-up app, in the exact JSON shapes PostHog sends. Demo mode runs the same parsing and screens
 * as a real project, and nothing leaves the phone.
 */
class DemoTransport(private val latencyMs: Long = 250) : Transport {

    override suspend fun execute(request: ApiRequest): String {
        delay(latencyMs)
        val path = request.path.substringAfter("/api/projects/").substringAfter('/')
        val parts = path.trim('/').split('/')
        val search = request.query["search"].orEmpty()
        val body: JsonElement = when {
            path == "query/" -> query(request.body["query"]!!)
            path == "dashboards/" -> page(dashboards.map(::dashboardSummary), search)
            parts[0] == "dashboards" -> dashboard(parts[1].toInt())
            path == "insights/" -> page(insights.map { it.json(withResult = false) }, search)
            parts[0] == "insights" -> insights.first { it.id == parts[1].toInt() }.json(withResult = true)
            path == "session_recordings/" -> json("results" to recordings(request), "has_next" to false)
            parts.getOrNull(2) == "snapshots" ->
                if (request.query["source"] == null) DemoReplay.sources(recordingStart(parts[1])) else return DemoReplay.blocks(parts[1], recordingStart(parts[1]))
            parts[0] == "session_recordings" -> recording(parts[1].substringAfterLast('-').toInt())
            path == "persons/" -> page(people.indices.map(::person), search)
            parts[0] == "persons" -> person(parts[1].substringAfterLast('-').toInt())
            path == "feature_flags/" -> page(flags(), search)
            path == "error_tracking/query/issues/" -> json("results" to issues(), "hasMore" to false)
            path == "error_tracking/query/issue_events/" -> json("results" to issueEvents(request.body.str("issueId").orEmpty()))
            else -> json("results" to emptyList<Any>())
        }
        return body.toString()
    }

    private val today: LocalDate = LocalDate.now(ZoneOffset.UTC)
    private val now: Instant = Instant.now()

    /** A steady weekly rhythm with growth and a little noise, the same on every run. */
    private fun wave(seed: Int, base: Double, days: Int, growth: Double = 0.012): List<Int> {
        val random = Random(seed)
        return (0 until days).map { index ->
            val weekday = today.minusDays((days - 1 - index).toLong()).dayOfWeek.value
            val weekend = if (weekday >= 6) 0.68 else 1.0
            (base * weekend * (1 + growth * (index - days + 30)) * random.nextDouble(0.9, 1.12)).roundToInt()
        }
    }

    private fun days(count: Int) = (count - 1 downTo 0).map { today.minusDays(it.toLong()).toString() }

    private fun query(query: JsonElement): JsonElement {
        if (query.str("kind") == "WebOverviewQuery") return json(
            "results" to listOf(
                webMetric("visitors", "unit", 8412.0, 9.4),
                webMetric("views", "unit", 31260.0, 12.1),
                webMetric("sessions", "unit", 11985.0, 7.9),
                webMetric("session duration", "duration_s", 194.0, -3.2),
                webMetric("bounce rate", "percentage", 38.6, -4.1, bad = true),
            ),
        )
        if (query.str("kind") == "WebStatsTableQuery") {
            val rows = when (query.str("breakdownBy")) {
                "Page" -> listOf("/" to 5120, "/pricing" to 1986, "/recipes" to 1544, "/blog/meal-prep" to 1207, "/download" to 903, "/login" to 611)
                "Country" -> listOf("US" to 2904, "GB" to 1120, "DE" to 874, "PK" to 742, "IN" to 690, "BR" to 402)
                "DeviceType" -> listOf("Mobile" to 5230, "Desktop" to 2871, "Tablet" to 311)
                "Browser" -> listOf("Chrome" to 4410, "Mobile Safari" to 2307, "Firefox" to 760, "Microsoft Edge" to 512)
                else -> listOf("\$direct" to 3340, "google.com" to 2716, "reddit.com" to 890, "news.ycombinator.com" to 514, "youtube.com" to 377)
            }
            return json("results" to rows.map { listOf(it.first, listOf(it.second, null), listOf(it.second * 3, null)) })
        }
        val sql = query.str("query").orEmpty()
        val rows: List<Any?> = when {
            sql.startsWith("SELECT toDate") -> {
                val count = Regex("INTERVAL (\\d+) DAY").find(sql)!!.groupValues[1].toInt() + 1
                val events = wave(1, 21000.0, count)
                val users = wave(2, 1450.0, count)
                val sessions = wave(3, 2100.0, count)
                days(count).mapIndexed { i, day -> listOf(day, events[i], users[i], sessions[i]) }
            }
            sql.startsWith("SELECT countIf") -> {
                val month = "INTERVAL 30 DAY" in sql
                val scale = if (month) 4.1 else 1.0
                listOf(listOf(138420 * scale, 124100 * scale, 6240 * scale * .6, 5710 * scale * .6, 13910 * scale, 14320 * scale).map { it.roundToInt() })
            }
            sql.startsWith("SELECT event, count") -> listOf(
                listOf("\$pageview", 52310, 5980), listOf("recipe_opened", 28744, 4210), listOf("\$autocapture", 21980, 5102),
                listOf("timer_started", 11207, 2388), listOf("meal_plan_saved", 6420, 1904), listOf("signup_completed", 1186, 1186),
                listOf("subscription_started", 312, 312),
            )
            sql.startsWith("SELECT properties FROM") -> listOf(listOf(eventProperties()))
            sql.startsWith("SELECT timestamp, event") -> query["values"].str("session").orEmpty().let { DemoReplay.events(it, recordingStart(it)) }
            sql.startsWith("SELECT uuid") -> events(query["values"].str("search").orEmpty().trim('%'))
            else -> emptyList()
        }
        return json("results" to rows)
    }

    private fun webMetric(key: String, kind: String, value: Double, change: Double, bad: Boolean = false) =
        json("key" to key, "kind" to kind, "value" to value, "changeFromPreviousPct" to change, "isIncreaseBad" to bad)

    // region Insights

    private inner class DemoInsight(
        val id: Int,
        val name: String,
        val description: String,
        val query: JsonObject,
        val result: () -> List<Any?>,
        val columns: List<String>? = null,
    ) {
        fun json(withResult: Boolean) = json(
            "id" to id, "short_id" to "demo$id", "name" to name, "description" to description, "query" to query,
            "result" to if (withResult) result() else null, "columns" to columns,
            "last_refresh" to now.minusSeconds(id * 97L).toString(),
        )
    }

    private fun trends(display: String, format: String = "numeric") = json(
        "kind" to "InsightVizNode",
        "source" to json("kind" to "TrendsQuery", "trendsFilter" to json("display" to display, "aggregationAxisFormat" to format)),
    )

    private fun viz(kind: String) = json("kind" to "InsightVizNode", "source" to json("kind" to kind))

    private fun series(label: String, data: List<Int>, vararg extra: Pair<String, Any?>) =
        json("label" to label, "data" to data, "days" to days(data.size), "count" to data.sum(), *extra)

    private val insights: List<DemoInsight> = listOf(
        DemoInsight(1, "Daily active users", "People who opened the app each day", trends("ActionsLineGraph"), {
            listOf(
                series("Active users", wave(2, 1450.0, 14), "compare_label" to "current"),
                series("Active users", wave(9, 1310.0, 14), "compare_label" to "previous"),
            )
        }),
        DemoInsight(2, "Signup to first recipe", "How many new people cook something", viz("FunnelsQuery"), {
            listOf("Opened app" to 4820, "Signed up" to 2913, "Opened a recipe" to 2207, "Started a timer" to 1094).mapIndexed { i, step ->
                json("name" to step.first, "order" to i, "count" to step.second, "average_conversion_time" to if (i == 0) null else 74.0 * i * i)
            }
        }),
        DemoInsight(3, "Weekly retention", "New people who come back", viz("RetentionQuery"), {
            val sizes = listOf(812, 790, 866, 901, 935, 978, 1012)
            val curve = listOf(1.0, .46, .35, .30, .27, .255, .25)
            sizes.mapIndexed { row, size ->
                json(
                    "date" to today.minusWeeks((sizes.size - 1 - row).toLong()).toString() + "T00:00:00Z", "label" to "Week $row",
                    "values" to curve.mapIndexed { i, share -> json("label" to "Week $i", "count" to if (i < sizes.size - row) (size * share * (1 + row * .015)).roundToInt().coerceAtMost(size) else 0) },
                )
            }
        }),
        DemoInsight(4, "Sessions by platform", "", trends("ActionsLineGraph"), {
            listOf("Android" to 980.0, "iOS" to 760.0, "Web" to 410.0).mapIndexed { i, (name, base) ->
                series(name, wave(20 + i, base, 14), "breakdown_value" to name)
            }
        }),
        DemoInsight(5, "Paying customers", "Active subscriptions right now", trends("BoldNumber"), {
            listOf(json("label" to "Subscriptions", "aggregated_value" to 2846, "compare_label" to "current"), json("label" to "Subscriptions", "aggregated_value" to 2611, "compare_label" to "previous"))
        }),
        DemoInsight(6, "Top countries", "", trends("WorldMap"), {
            listOf("United States" to 2904, "United Kingdom" to 1120, "Germany" to 874, "Pakistan" to 742, "India" to 690, "Brazil" to 402)
                .map { json("label" to it.first, "breakdown_value" to it.first, "aggregated_value" to it.second, "data" to emptyList<Int>()) }
        }),
        DemoInsight(7, "New, returning, resurrecting, dormant", "Where each day's users come from", viz("LifecycleQuery"), {
            listOf("new" to 310.0, "returning" to 890.0, "resurrecting" to 140.0, "dormant" to -260.0).mapIndexed { i, (status, base) ->
                series(status, wave(30 + i, base, 14), "status" to status)
            }
        }),
        DemoInsight(8, "Slowest screens", "95th percentile load time", json("kind" to "DataTableNode", "source" to json("kind" to "HogQLQuery")), {
            listOf(listOf("Meal planner", 2.41, 8120), listOf("Search", 1.87, 12044), listOf("Recipe", 1.12, 28744), listOf("Shopping list", 0.86, 5310), listOf("Profile", 0.52, 3021))
        }, listOf("screen", "p95_seconds", "views")),
        DemoInsight(9, "Recipes cooked per day", "", trends("ActionsBar"), { listOf(series("timer_started", wave(41, 1580.0, 14))) }),
    )

    private val dashboards = listOf(
        Triple(1, "Product overview", listOf(5, 1, 2, 4, 3, 6)),
        Triple(2, "Growth", listOf(7, 2, 9)),
        Triple(3, "Performance", listOf(8, 4)),
    )

    private fun dashboardSummary(it: Triple<Int, String, List<Int>>) =
        json("id" to it.first, "name" to it.second, "description" to "${it.third.size} insights", "pinned" to (it.first == 1))

    private fun dashboard(id: Int): JsonElement {
        val dashboard = dashboards.first { it.first == id }
        return JsonObject(
            dashboardSummary(dashboard) + ("tiles" to value(
                dashboard.third.mapIndexed { index, insight ->
                    json("id" to index, "insight" to insights.first { it.id == insight }.json(true), "layouts" to json("sm" to json("x" to 0, "y" to index)))
                },
            )),
        )
    }

    // endregion
    // region Lists

    private val people = listOf(
        "maya.ortiz" to "Mexico City", "liam.chen" to "Toronto", "sana.malik" to "Lahore", "jonas.weber" to "Berlin",
        "priya.nair" to "Kochi", "tom.baker" to "Leeds", "aiko.mori" to "Osaka", "lucas.silva" to "Recife",
    )

    private fun email(index: Int) = people[index % people.size].first + "@example.com"

    private fun recordingStart(id: String): Instant = now.minusSeconds(1500L + (id.substringAfterLast('-').toIntOrNull() ?: 0) * 5200L)

    private fun recording(index: Int): JsonObject {
        val start = recordingStart("demo-$index")
        return json(
            "id" to "demo-$index", "distinct_id" to "user-$index", "start_time" to start.toString(),
            "end_time" to start.plusMillis(DemoReplay.LENGTH_MS).toString(), "recording_duration" to DemoReplay.LENGTH_MS / 1000,
            "active_seconds" to 24 + index % 5, "click_count" to 6 + index * 3 % 11, "keypress_count" to index * 7 % 23,
            "console_error_count" to if (index % 4 == 1) 2 else 0, "start_url" to if (index % 2 == 0) "" else "https://savora.example/recipes",
            "snapshot_source" to if (index % 2 == 0) "mobile" else "web", "ongoing" to false,
            "person" to json("name" to email(index), "properties" to json("email" to email(index))),
        )
    }

    private fun recordings(request: ApiRequest): List<JsonObject> {
        val all = (0 until 9).map(::recording)
        val field = when (request.query["order"]) {
            "console_error_count" -> "console_error_count"
            "activity_score" -> "click_count"
            else -> return if ("having_predicates" in request.query && "60" in request.query.getValue("having_predicates")) emptyList() else all
        }
        return all.sortedByDescending { it.str(field)?.toInt() }
    }

    private fun events(search: String): List<List<Any?>> {
        val random = Random(7)
        val names = listOf("\$pageview", "recipe_opened", "timer_started", "\$autocapture", "meal_plan_saved", "\$screen", "signup_completed", "\$exception")
        val places = listOf("/recipes/ramen", "/pricing", "Recipe", "Meal planner", "/", "Shopping list")
        var at = now
        return (0 until 40).map { index ->
            at = at.minusSeconds(random.nextLong(4, 190))
            listOf("event-$index", names[random.nextInt(names.size)], at.toString(), email(random.nextInt(8)), places[random.nextInt(places.size)], listOf("Android", "iOS", "Mac OS X", "Windows")[random.nextInt(4)])
        }.filter { search.isBlank() || (it[1] as String).contains(search, ignoreCase = true) }
    }

    private fun eventProperties() = json(
        "\$os" to "Android", "\$os_version" to "16", "\$app_version" to "4.2.0", "\$screen_name" to "Recipe", "\$geoip_country_name" to "Germany",
        "\$geoip_city_name" to "Berlin", "\$device_type" to "Mobile", "\$lib" to "posthog-android", "recipe_id" to 1842, "recipe_name" to "Miso ramen", "servings" to 2, "is_premium" to true,
    )

    private fun person(index: Int) = json(
        "id" to "person-$index", "uuid" to "person-$index", "name" to email(index), "distinct_ids" to listOf("user-$index"),
        "created_at" to now.minusSeconds(86400L * (index * 9 + 3)).toString(),
        "properties" to json(
            "email" to email(index), "\$geoip_city_name" to people[index].second, "plan" to if (index % 3 == 0) "Plus" else "Free",
            "recipes_saved" to 4 + index * 11, "\$initial_referring_domain" to if (index % 2 == 0) "google.com" else "\$direct",
        ),
    )

    private fun flags() = listOf(
        flag(1, "new-meal-planner", "Drag and drop planner", true, 50, listOf("plan exact Plus")),
        flag(2, "onboarding-test", "Which first screen keeps more people", true, 100, emptyList(), listOf("control" to 34, "video" to 33, "quiz" to 33)),
        flag(3, "offline-recipes", "Save recipes for offline cooking", true, 10, emptyList()),
        flag(4, "holiday-banner", "Seasonal banner on the home screen", false, 100, emptyList()),
    )

    private fun flag(id: Int, key: String, name: String, active: Boolean, rollout: Int, conditions: List<String>, variants: List<Pair<String, Int>> = emptyList()) = json(
        "id" to id, "key" to key, "name" to name, "active" to active, "created_at" to now.minusSeconds(86400L * id * 12).toString(),
        "filters" to json(
            "groups" to listOf(json("rollout_percentage" to rollout, "properties" to conditions.map { it.split(' ') }.map { json("key" to it[0], "operator" to it[1], "value" to listOf(it[2])) })),
            "multivariate" to if (variants.isEmpty()) null else json("variants" to variants.map { json("key" to it.first, "rollout_percentage" to it.second) }),
        ),
    )

    private val errorList = listOf(
        Triple("TimeoutException", "Recipe image did not load within 10000 ms", 842),
        Triple("IllegalStateException", "Timer service stopped before the timer ended", 317),
        Triple("TypeError", "Cannot read properties of undefined (reading 'servings')", 128),
        Triple("SQLiteFullException", "database or disk is full", 36),
    )

    private fun issues() = errorList.mapIndexed { index, (name, message, count) ->
        json(
            "id" to "issue-$index", "name" to name, "description" to message, "status" to "active", "library" to if (index == 2) "web" else "posthog-android",
            "first_seen" to now.minusSeconds(86400L * (index * 4 + 2)).toString(), "last_seen" to now.minusSeconds(420L * (index * index * 9 + 1)).toString(),
            "aggregations" to json(
                "occurrences" to count, "users" to count / 3, "sessions" to count / 2,
                "volume_buckets" to wave(50 + index, count / 24.0, 24, 0.0).map { json("label" to "", "value" to it) },
            ),
        )
    }

    private fun issueEvents(issueId: String): List<JsonObject> {
        val (name, message, _) = errorList[issueId.substringAfterLast('-').toIntOrNull() ?: 0]
        fun frame(function: String, source: String, line: Int, inApp: Boolean) = json("resolved_name" to function, "source" to source, "line" to line, "in_app" to inApp)
        return (0 until 5).map { index ->
            json(
                "uuid" to "occurrence-$index", "timestamp" to now.minusSeconds(420L + index * 5400).toString(),
                "properties" to json(
                    "\$os" to if (index % 2 == 0) "Android 16" else "Android 15", "\$session_id" to "demo-${index * 2}",
                    "\$exception_list" to listOf(
                        json(
                            "type" to name, "value" to message,
                            "stacktrace" to json(
                                "frames" to listOf(
                                    frame("dispatchMessage", "android/os/Handler.java", 107, false), frame("invokeSuspend", "kotlinx/coroutines/DispatchedTask.kt", 108, false),
                                    frame("loadRecipe", "com/savora/recipe/RecipeViewModel.kt", 64, true), frame("fetchImage", "com/savora/net/ImageLoader.kt", 131, true),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
    }

    // endregion

    private fun page(items: List<JsonObject>, search: String): JsonObject {
        val found = items.filter { search.isBlank() || it.toString().contains(search, ignoreCase = true) }
        return json("count" to found.size, "next" to null, "results" to found)
    }

    companion object {
        const val PROJECT_ID = 1L
        const val PROJECT_NAME = "Savora (demo)"
    }
}

internal fun json(vararg pairs: Pair<String, Any?>) = JsonObject(pairs.associate { (key, item) -> key to value(item) })

internal fun value(item: Any?): JsonElement = when (item) {
    null -> JsonNull
    is JsonElement -> item
    is Number -> JsonPrimitive(item)
    is Boolean -> JsonPrimitive(item)
    is Collection<*> -> JsonArray(item.map(::value))
    else -> JsonPrimitive(item.toString())
}
