package com.lagradost.cloudstream3.desktop.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchStatusSyncTest {

    @Test
    fun completionNeedsMoreThan85Percent() {
        assertFalse(WatchStatusSync.isCompleted(85, 100), "exactly 85% is not more than 85%")
        assertTrue(WatchStatusSync.isCompleted(86, 100))
        assertTrue(WatchStatusSync.isCompleted(95, 100))
        assertFalse(WatchStatusSync.isCompleted(50, 100))
    }

    @Test
    fun unknownDurationIsNeverCompleted() {
        assertFalse(WatchStatusSync.isCompleted(500, 0))
    }

    @Test
    fun showNeedsEveryListedEpisodeCompleted() {
        val listed = listOf("1x1", "1x2", "1x3")
        assertFalse(WatchStatusSync.showFinished(listed, setOf("1x1", "1x2")))
        assertTrue(WatchStatusSync.showFinished(listed, setOf("1x1", "1x2", "1x3")))
    }

    @Test
    fun showWithoutAKnownEpisodeListIsNotFinished() {
        assertFalse(WatchStatusSync.showFinished(emptyList(), setOf("1x1")))
    }

    @Test
    fun episodeKeyTreatsMissingSeasonOrNumberAsZero() {
        assertEquals("0x0", WatchStatusSync.episodeKey(null, null))
        assertEquals("2x5", WatchStatusSync.episodeKey(2, 5))
    }
}
