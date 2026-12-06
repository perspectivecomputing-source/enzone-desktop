package com.lagradost.cloudstream3.desktop.storage

import kotlin.test.Test
import kotlin.test.assertEquals

class NewestFirstTest {

    private fun bookmark(name: String, updatedAt: Long) =
        DesktopBookmark(id = name, name = name, url = name, apiName = "MultiMovie", posterUrl = null, updatedAt = updatedAt)

    @Test
    fun sortsByTimestampDescending() {
        val sorted = newestFirst(listOf(bookmark("old", 100), bookmark("new", 300), bookmark("mid", 200)))
        assertEquals(listOf("new", "mid", "old"), sorted.map { it.name })
    }

    @Test
    fun tiesAndLegacyEntriesFallBackToLaterPositionFirst() {
        // Legacy entries (0) keep insertion order, so the last one added shows first.
        val sorted = newestFirst(listOf(bookmark("a", 0), bookmark("b", 0), bookmark("c", 0)))
        assertEquals(listOf("c", "b", "a"), sorted.map { it.name })
    }

    @Test
    fun timestampedEntriesSitAboveLegacyEntries() {
        val sorted = newestFirst(listOf(bookmark("legacy", 0), bookmark("dated", 500)))
        assertEquals(listOf("dated", "legacy"), sorted.map { it.name })
    }
}
