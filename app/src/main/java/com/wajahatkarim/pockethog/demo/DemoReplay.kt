package com.wajahatkarim.pockethog.demo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Instant

/** A short made-up session: an app recording drawn with PostHog's mobile wireframes, or a web page recording in rrweb's DOM format. */
internal object DemoReplay {
    const val LENGTH_MS = 32_000L
    private const val WIDTH = 390
    private const val HEIGHT = 800

    fun sources(start: Instant) = json(
        "sources" to listOf(
            json(
                "source" to "blob_v2", "blob_key" to "0",
                "start_timestamp" to start.toString(), "end_timestamp" to start.plusMillis(LENGTH_MS).toString(),
            ),
        ),
    )

    private fun isWeb(id: String) = (id.substringAfterLast('-').toIntOrNull() ?: 0) % 2 == 1

    fun events(id: String, start: Instant): List<List<Any?>> = if (isWeb(id)) listOf(
        listOf(start.plusSeconds(1).toString(), "\$pageview", null, "/recipes", null),
        listOf(start.plusMillis(7_600).toString(), "\$autocapture", null, "/recipes", null),
        listOf(start.plusSeconds(8).toString(), "recipe_opened", null, "/recipes", null),
        listOf(start.plusSeconds(32).toString(), "\$autocapture", null, "/recipes", null),
    ) else listOf(
        listOf(start.plusSeconds(1).toString(), "\$screen", "Recipes", null, null),
        listOf(start.plusSeconds(7).toString(), "recipe_opened", "Recipe", null, null),
        listOf(start.plusSeconds(8).toString(), "\$screen", "Recipe", null, null),
        listOf(start.plusSeconds(15).toString(), "timer_started", "Recipe", null, null),
        listOf(start.plusSeconds(23).toString(), "\$exception", "Recipe", null, "Timer service stopped before the timer ended"),
        listOf(start.plusSeconds(27).toString(), "meal_plan_saved", "Meal planner", null, null),
    )

    fun blocks(id: String, start: Instant): String {
        val events = if (isWeb(id)) webSession(start.toEpochMilli()) else appSession(start.toEpochMilli())
        return events.joinToString("\n") { JsonArray(listOf(value("window-1"), it)).toString() }
    }

    private fun event(type: Int, at: Long, data: JsonObject) = json("type" to type, "timestamp" to at, "data" to data)

    private fun tap(at: Long, x: Int, y: Int) = listOf(
        event(3, at, json("source" to 2, "type" to 7, "id" to 5, "x" to x, "y" to y, "pointerType" to 2)),
        event(3, at + 120, json("source" to 2, "type" to 9, "id" to 5, "x" to x, "y" to y, "pointerType" to 2)),
    )

    // region App recording

    private var nextId = 100
    private fun box(x: Int, y: Int, w: Int, h: Int, color: String, radius: Int = 0) = json(
        "id" to nextId++, "type" to "rectangle", "x" to x, "y" to y, "width" to w, "height" to h,
        "style" to json("backgroundColor" to color, "borderRadius" to radius, "borderColor" to color),
    )

    private fun label(x: Int, y: Int, w: Int, h: Int, text: String, size: Int, color: String = "#1C2430", align: String = "left") = json(
        "id" to nextId++, "type" to "text", "text" to text, "x" to x, "y" to y, "width" to w, "height" to h,
        "style" to json("color" to color, "fontSize" to size, "fontFamily" to "sans-serif", "horizontalAlign" to align, "verticalAlign" to "center"),
    )

    private fun screen(at: Long, name: String, wireframes: List<JsonObject>) = listOf(
        event(4, at, json("href" to name, "width" to WIDTH, "height" to HEIGHT)),
        event(2, at + 1, json("initialOffset" to json("top" to 0, "left" to 0), "wireframes" to (listOf(box(0, 0, WIDTH, HEIGHT, "#FFFFFF")) + wireframes))),
    )

    private val dishes = listOf(
        Triple("Miso ramen", "35 min · serves 2", "#F2B880"), Triple("Green shakshuka", "25 min · serves 3", "#A9C98F"),
        Triple("Chicken karahi", "50 min · serves 4", "#E08E6D"), Triple("Lemon orzo", "20 min · serves 2", "#F3DC8A"),
    )

    private fun list(selected: Int? = null) = buildList {
        add(label(24, 56, 300, 40, "Recipes", 30))
        add(box(24, 112, 342, 48, "#EEF1F6", 24))
        add(label(48, 112, 280, 48, "Search 1,200 recipes", 15, "#6B7686"))
        dishes.forEachIndexed { index, (name, info, color) ->
            val top = 184 + index * 140
            add(box(24, top, 342, 124, if (index == selected) "#E3EAF8" else "#F7F8FB", 18))
            add(box(36, top + 12, 100, 100, color, 14))
            add(label(152, top + 28, 200, 28, name, 18))
            add(label(152, top + 60, 200, 24, info, 14, "#6B7686"))
        }
    }

    private fun recipe(timer: String?, error: Boolean = false) = buildList {
        add(box(0, 0, WIDTH, 290, "#F2B880"))
        add(box(115, 60, 160, 160, "#FFFFFF", 80))
        add(box(140, 85, 110, 110, "#D9773F", 55))
        add(label(24, 312, 340, 40, "Miso ramen", 30))
        add(label(24, 354, 340, 24, "35 min · serves 2 · easy", 15, "#6B7686"))
        listOf("Simmer the broth for 20 minutes", "Boil noodles until just tender", "Top with egg, corn and scallions").forEachIndexed { index, step ->
            add(box(24, 404 + index * 64, 32, 32, "#27406F", 16))
            add(label(24, 404 + index * 64, 32, 32, "${index + 1}", 15, "#FFFFFF", "center"))
            add(label(72, 404 + index * 64, 294, 32, step, 16))
        }
        add(box(24, 700, 342, 60, if (timer == null) "#27406F" else "#F47230", 30))
        add(label(24, 700, 342, 60, timer ?: "Start timer", 18, "#FFFFFF", "center"))
        if (error) {
            add(box(24, 620, 342, 56, "#7A1F1F", 14))
            add(label(40, 620, 310, 56, "Timer stopped. Please start it again.", 15, "#FFFFFF"))
        }
    }

    private fun planner() = buildList {
        add(label(24, 56, 300, 40, "Meal planner", 30))
        listOf("Mon", "Tue", "Wed", "Thu", "Fri").forEachIndexed { index, day ->
            val top = 124 + index * 112
            add(label(24, top, 60, 96, day, 17, "#6B7686"))
            add(box(92, top, 274, 96, if (index == 1) "#FBE3D2" else "#F7F8FB", 16))
            add(label(112, top, 234, 96, if (index == 1) "Miso ramen" else "Add a meal", 17, if (index == 1) "#1C2430" else "#98A1AE"))
        }
        add(box(24, 716, 342, 56, "#1E7F4F", 28))
        add(label(24, 716, 342, 56, "Plan saved", 17, "#FFFFFF", "center"))
    }

    private fun appSession(start: Long): List<JsonObject> = buildList {
        addAll(screen(start, "Recipes", list()))
        addAll(tap(start + 6_200, 190, 250))
        addAll(screen(start + 6_500, "Recipes", list(selected = 0)))
        addAll(screen(start + 7_300, "Recipe", recipe(null)))
        addAll(tap(start + 14_600, 190, 730))
        for (second in 0..7) addAll(screen(start + 15_000 + second * 1000L, "Recipe", recipe("19:${59 - second}")))
        addAll(screen(start + 23_000, "Recipe", recipe(null, error = true)))
        addAll(tap(start + 26_000, 330, 780))
        addAll(screen(start + 26_600, "Meal planner", planner()))
        addAll(tap(start + 29_500, 190, 744))
        add(event(3, start + LENGTH_MS, json("source" to 2, "type" to 9, "id" to 5, "x" to 190, "y" to 744)))
    }

    // endregion
    // region Web recording

    private fun element(id: Int, tag: String, style: String = "", vararg children: JsonObject) = json(
        "type" to 2, "id" to id, "tagName" to tag, "attributes" to json("style" to style), "childNodes" to children.toList(),
    )

    private fun text(id: Int, content: String) = json("type" to 3, "id" to id, "textContent" to content)

    private fun webSession(start: Long): List<JsonObject> = buildList {
        val cards = dishes.mapIndexed { index, (name, info, color) ->
            val id = 40 + index * 10
            element(
                id, "div", "background:#fff;border-radius:16px;overflow:hidden;box-shadow:0 1px 4px rgba(0,0,0,.12)",
                element(id + 1, "div", "height:150px;background:$color"),
                element(id + 2, "h3", "margin:14px 16px 4px;font-size:20px", text(id + 3, name)),
                element(id + 4, "p", "margin:0 16px 18px;color:#6B7686", text(id + 5, info)),
            )
        }
        val body = element(
            5, "body", "margin:0;background:#F4F6FA;font-family:sans-serif;color:#1C2430",
            element(6, "header", "background:#27406F;color:#fff;padding:22px 40px;font-size:24px;font-weight:700", text(7, "Savora")),
            element(8, "h1", "margin:36px 40px 20px;font-size:36px", text(9, "What are we cooking tonight?")),
            element(10, "div", "display:grid;grid-template-columns:repeat(2,1fr);gap:24px;margin:0 40px 60px", *cards.toTypedArray()),
        )
        val document = json("type" to 0, "id" to 1, "childNodes" to listOf(json("type" to 1, "id" to 2, "name" to "html", "publicId" to "", "systemId" to ""), element(3, "html", "", element(4, "head"), body)))
        add(event(4, start, json("href" to "https://savora.example/recipes", "width" to 900, "height" to 760)))
        add(event(2, start + 1, json("node" to document, "initialOffset" to json("top" to 0, "left" to 0))))
        for (step in 0..58) {
            val x = 120 + step * 9
            val y = 620 - step * 5
            add(event(3, start + 1500 + step * 100L, json("source" to 1, "positions" to listOf(json("x" to x, "y" to y, "id" to 5, "timeOffset" to 0)))))
        }
        add(event(3, start + 7_600, json("source" to 2, "type" to 2, "id" to 50, "x" to 642, "y" to 330)))
        add(
            event(
                3, start + 7_900,
                json(
                    "source" to 0, "texts" to emptyList<Any>(), "removes" to emptyList<Any>(),
                    "attributes" to listOf(json("id" to 50, "attributes" to json("style" to "background:#fff;border-radius:16px;overflow:hidden;outline:4px solid #F47230"))),
                    "adds" to emptyList<Any>(),
                ),
            ),
        )
        add(event(3, start + 15_000, json("source" to 3, "id" to 1, "x" to 0, "y" to 180)))
        add(event(3, start + 23_000, json("source" to 3, "id" to 1, "x" to 0, "y" to 0)))
        for (step in 0..40) add(event(3, start + 24_000 + step * 180L, json("source" to 1, "positions" to listOf(json("x" to 640 - step * 8, "y" to 330 + step * 6, "id" to 5, "timeOffset" to 0)))))
        add(event(3, start + LENGTH_MS, json("source" to 2, "type" to 2, "id" to 40, "x" to 300, "y" to 560)))
    }

    // endregion
}
