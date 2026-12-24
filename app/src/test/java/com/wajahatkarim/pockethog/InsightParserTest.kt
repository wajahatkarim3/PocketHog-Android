package com.wajahatkarim.pockethog

import com.wajahatkarim.pockethog.data.InsightContent
import com.wajahatkarim.pockethog.data.InsightParser
import com.wajahatkarim.pockethog.ui.charts.niceTicks
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightParserTest {
    private fun parse(query: String, result: String?, columns: List<String> = emptyList()) =
        InsightParser.parse(Json.parseToJsonElement(query), result?.let(Json::parseToJsonElement), columns)

    private fun viz(source: String) = """{"kind":"InsightVizNode","source":$source}"""

    @Test
    fun `a missing result is not the same as an empty one`() {
        assertEquals(InsightContent.NotComputed, parse(viz("""{"kind":"TrendsQuery"}"""), null))
        assertEquals(InsightContent.Empty, parse(viz("""{"kind":"TrendsQuery"}"""), "[]"))
    }

    @Test
    fun `trends keep the previous period apart`() {
        val content = parse(
            viz("""{"kind":"TrendsQuery"}"""),
            """[{"label":"${'$'}pageview","data":[1,2.5],"days":["2026-12-01","2026-12-02"],"compare_label":"current"},
                {"label":"${'$'}pageview","data":[3,4],"days":["2026-11-29","2026-11-30"],"compare_label":"previous"}]""",
        ) as InsightContent.TimeSeries
        assertEquals(listOf("2026-12-01", "2026-12-02"), content.labels)
        assertEquals(listOf(false, true), content.series.map { it.previous })
        assertEquals("Pageview", content.series[0].name)
        assertEquals(listOf(1.0, 2.5), content.series[0].values)
    }

    @Test
    fun `value bars rank breakdowns`() {
        val content = parse(
            viz("""{"kind":"TrendsQuery","trendsFilter":{"display":"ActionsBarValue"}}"""),
            """[{"data":[],"days":[],"aggregated_value":1,"breakdown_value":"accounts.google.com"},
                {"data":[],"days":[],"aggregated_value":2,"breakdown_value":"${'$'}direct"},
                {"data":[],"days":[],"aggregated_value":0,"breakdown_value":"${'$'}${'$'}_posthog_breakdown_null_${'$'}${'$'}"}]""",
        ) as InsightContent.Ranked
        assertEquals(listOf("Direct", "accounts.google.com", "None"), content.items.map { it.first })
    }

    @Test
    fun `funnels read with and without a breakdown`() {
        val steps = """[{"name":"${'$'}pageview","custom_name":"Viewed","count":3,"average_conversion_time":null},{"name":"signup","count":1,"average_conversion_time":12.5}]"""
        val query = viz("""{"kind":"FunnelsQuery","funnelsFilter":{"funnelVizType":"steps"}}""")
        val single = parse(query, steps) as InsightContent.Funnel
        assertEquals(listOf("Viewed", "signup"), single.groups.single().steps.map { it.name })
        assertEquals(2, (parse(query, "[$steps,$steps]") as InsightContent.Funnel).groups.size)
    }

    @Test
    fun `retention hides periods that have not happened`() {
        fun cohort(date: String, vararg counts: Int) =
            """{"date":"${date}T00:00:00Z","label":"x","values":[${counts.withIndex().joinToString { (i, c) -> """{"label":"Week $i","count":$c}""" }}]}"""
        val content = parse(viz("""{"kind":"RetentionQuery"}"""), "[${cohort("2026-12-13", 10, 4)},${cohort("2026-12-20", 8, 0)}]") as InsightContent.Retention
        assertEquals(listOf(10.0, 4.0), content.cohorts[0].values)
        assertEquals(listOf(8.0), content.cohorts[1].values)
        assertEquals("Dec 13", content.cohorts[0].label)
    }

    @Test
    fun `sql results become a table and unknown kinds do not crash`() {
        val table = parse("""{"kind":"DataTableNode","source":{"kind":"HogQLQuery"}}""", """[["a",1],["b",null]]""", listOf("name", "n")) as InsightContent.Table
        assertEquals(listOf(listOf("a", "1"), listOf("b", "–")), table.rows)
        assertTrue(parse(viz("""{"kind":"FutureQuery"}"""), "[1]") is InsightContent.Unsupported)
    }

    @Test
    fun `axis ticks are clean and include zero`() {
        assertEquals(listOf(0.0, 1000.0, 2000.0, 3000.0), niceTicks(900.0, 2100.0))
        assertTrue(niceTicks(-260.0, 1200.0).let { it.first() <= -260 && it.last() >= 1200 && 0.0 in it })
        assertEquals(0.0, niceTicks(0.0, 0.0).first(), 0.0)
    }
}
