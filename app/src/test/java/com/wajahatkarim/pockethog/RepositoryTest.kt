package com.wajahatkarim.pockethog

import com.wajahatkarim.pockethog.data.Credential
import com.wajahatkarim.pockethog.data.InsightContent
import com.wajahatkarim.pockethog.data.IssueSort
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.RecordingFilter
import com.wajahatkarim.pockethog.data.Session
import com.wajahatkarim.pockethog.data.WebBreakdown
import com.wajahatkarim.pockethog.demo.DemoTransport
import com.wajahatkarim.pockethog.net.ApiRequest
import com.wajahatkarim.pockethog.net.ReadOnlyPolicy
import com.wajahatkarim.pockethog.net.ResponseCache
import com.wajahatkarim.pockethog.net.Transport
import com.wajahatkarim.pockethog.net.get
import com.wajahatkarim.pockethog.net.str
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val session = Session("https://us.posthog.com", Credential.ApiKey("phx_secret"), 1, "Test", "")
    private val requests = mutableListOf<ApiRequest>()
    private var clock = 0L

    private fun repository(cache: ResponseCache? = null, answer: Transport = DemoTransport(0)) =
        PostHogRepository(session, { request -> ReadOnlyPolicy.check(request); requests += request; answer.execute(request) }, cache) { clock }

    @Test
    fun `every demo screen parses and only reads`() = runTest {
        val repository = repository()
        assertEquals(7, repository.daily(7, false).last().value.size)
        assertEquals(30, repository.daily(30, false).last().value.size)
        assertTrue(repository.totals(7, false).last().value.users.percent!! > 0)
        assertTrue(repository.topEvents(7, false).last().value.isNotEmpty())
        repository.dashboards(null, "", false).last().value.items.forEach { summary ->
            val dashboard = repository.dashboard(summary.id, false).last().value
            assertTrue(dashboard.tiles.none { it.insight!!.content is InsightContent.Unsupported || it.insight.content == InsightContent.Empty })
        }
        assertEquals(9, repository.insights(null, "", false).last().value.items.size)
        val recordings = repository.recordings(RecordingFilter(), null, false).last().value.items
        assertTrue(recordings.isNotEmpty())
        assertTrue(repository.sessionEvents(recordings[0]).last().value.isNotEmpty())
        assertEquals(1, repository.snapshotSources(recordings[0].id).size)
        assertTrue(repository.events("", null, null, false).last().value.items.isNotEmpty())
        assertTrue(repository.eventProperties("event-1", "2026-12-24T00:00:00Z").last().value.isNotEmpty())
        assertTrue(repository.persons(null, "sana", false).last().value.items.single().name.startsWith("sana"))
        assertTrue(repository.issues("-7d", IssueSort.USERS, null, false).last().value.items.isNotEmpty())
        assertTrue(repository.issueOccurrences("issue-0", "-7d", false).last().value[0].frames.first().inApp)
        assertTrue(repository.flags(null, "", false).last().value.items.any { it.variants.size == 3 })
        assertEquals(5, repository.webOverview("-7d", false).last().value.size)
        WebBreakdown.entries.forEach { assertTrue(repository.webBreakdown(it, "-7d", false).last().value.isNotEmpty()) }
    }

    @Test
    fun `search text never becomes part of the sql`() = runTest {
        repository().events("x' OR 1=1 --", null, null, false).last()
        val query = requests.single().body["query"]
        assertFalse("1=1" in query.str("query")!!)
        assertEquals("%x' OR 1=1 --%", query["values"].str("search"))
    }

    @Test
    fun `saved answers are reused until they expire`() = runTest {
        val cache = ResponseCache(folder.newFolder())
        val repository = repository(cache)
        clock = System.currentTimeMillis()
        repository.flags(null, "", false).last()
        assertEquals(1, repository.flags(null, "", false).toList().size)
        assertEquals("fresh copy, no second request", 1, requests.size)

        repository.flags(null, "", force = true).last()
        assertEquals("refreshing twice in a few seconds asks once", 1, requests.size)

        clock += 11 * 60_000
        val emitted = repository.flags(null, "", false).toList()
        assertEquals("old copy first, then the new one", listOf(true, false), emitted.map { it.refreshing })
        assertEquals(2, requests.size)
    }

    @Test
    fun `the session never prints its key`() {
        assertFalse("phx_secret" in session.toString())
        assertFalse("secret" in session.copy(credential = Credential.OAuth("id", "pha_secret", "phr_secret", 0)).toString())
    }

    @Test
    fun `the cache stays under its size limit`() {
        val cache = ResponseCache(folder.newFolder(), maxBytes = 1000)
        repeat(20) { cache.put("key$it", "x".repeat(200)) }
        assertTrue(cache.sizeBytes() <= 1000)
        cache.clear()
        assertEquals(0L, cache.sizeBytes())
    }
}
