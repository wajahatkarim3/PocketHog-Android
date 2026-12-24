package com.wajahatkarim.pockethog

import com.wajahatkarim.pockethog.data.Format
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun `generated ids become short visitor names and real names stay`() {
        assertEquals("Visitor 02bbf1", Format.person("01a2a6d3-3ae0-738e-9c3d-55402e02bbf1"))
        assertEquals("maya@example.com", Format.person("maya@example.com"))
        assertEquals("Anonymous", Format.person(""))
    }

    @Test
    fun `counts and paths read naturally`() {
        assertEquals("1 click", Format.count(1, "click"))
        assertEquals("22 clicks", Format.count(22, "click"))
        assertEquals("/jobs/1", Format.path("https://example.com/jobs/1?ref=x#top"))
        assertEquals("/", Format.path("https://example.com/"))
        assertEquals("example.com", Format.path("https://example.com"))
        assertEquals("", Format.path(""))
    }
}
