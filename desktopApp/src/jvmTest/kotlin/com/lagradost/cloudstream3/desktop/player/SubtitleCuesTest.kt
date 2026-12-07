package com.lagradost.cloudstream3.desktop.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SubtitleCuesTest {
    @Test
    fun parsesSrtAndShowsTheCueOnlyInsideItsWindow() {
        val cues = SubtitleCues.parse(
            """
            1
            00:00:01,000 --> 00:00:04,000
            Hello
            there

            2
            00:00:05,500 --> 00:00:06,000
            Next
            """.trimIndent()
        )
        assertEquals(2, cues.size)
        assertEquals("Hello\nthere", SubtitleCues.textAt(cues, 1_000))
        assertEquals("Hello\nthere", SubtitleCues.textAt(cues, 3_999))
        assertNull(SubtitleCues.textAt(cues, 4_000))
        assertEquals("Next", SubtitleCues.textAt(cues, 5_500))
    }

    @Test
    fun parsesWebVttWithoutHoursAndStripsTags() {
        val cues = SubtitleCues.parse(
            """
            WEBVTT

            00:01.000 --> 00:04.000
            <i>Hello</i><br>there

            NOTE this is a comment

            00:00:05.500 --> 00:00:06.000 align:middle
            Next
            """.trimIndent()
        )
        assertEquals("Hello\nthere", SubtitleCues.textAt(cues, 2_000))
        assertEquals("Next", SubtitleCues.textAt(cues, 5_700))
    }

    @Test
    fun parsesAssDialogueAndStripsOverrideTags() {
        val cues = SubtitleCues.parse(
            """
            [Script Info]
            ScriptType: v4.00+

            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,{\i1}Hello{\i0}\Nthere
            """.trimIndent()
        )
        assertEquals("Hello\nthere", SubtitleCues.textAt(cues, 1_500))
        assertNull(SubtitleCues.textAt(cues, 4_000))
    }
}
