package com.lagradost.cloudstream3.desktop.library

import com.lagradost.cloudstream3.desktop.library.LetterboxdImport.Candidate
import com.lagradost.cloudstream3.desktop.library.LetterboxdImport.Film
import com.lagradost.cloudstream3.desktop.library.LetterboxdImport.Pick
import com.lagradost.cloudstream3.desktop.library.LetterboxdImport.Status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LetterboxdImportTest {

    private fun candidate(name: String, year: Int?) = Candidate(name, year, "https://tmdb/$name/$year", null)

    @Test
    fun parsesQuotedFieldsWithCommasAndQuotes() {
        val text = "Date,Name,Year,Letterboxd URI\n" +
            "2024-01-02,\"Hannah, Again\",2019,https://boxd.it/1\n" +
            "2024-01-03,\"The \"\"Quote\"\" Film\",1999,https://boxd.it/2\n"
        val rows = LetterboxdImport.parseRows(text)
        assertEquals(listOf("Hannah, Again", "2019"), rows[1].slice(1..2))
        assertEquals("The \"Quote\" Film", rows[2][1])
    }

    @Test
    fun skipsBlankLinesAndHandlesCrLf() {
        val rows = LetterboxdImport.parseRows("Name,Year\r\n\r\nDune,2021\r\n")
        assertEquals(2, rows.size)
        assertEquals(listOf("Dune", "2021"), rows[1])
    }

    @Test
    fun pickMatchAcceptsSingleYearMatch() {
        val pick = LetterboxdImport.pickMatch(Film("Dune", 2021), listOf(candidate("Dune: Part One", 2021), candidate("Dune", 1984)))
        assertIs<Pick.Found>(pick)
        assertEquals("Dune: Part One", pick.candidate.name)
    }

    @Test
    fun pickMatchPrefersExactTitleWhenYearIsShared() {
        val pick = LetterboxdImport.pickMatch(
            Film("Her", 2013),
            listOf(candidate("Her Story", 2013), candidate("Her", 2013)),
        )
        assertIs<Pick.Found>(pick)
        assertEquals("Her", pick.candidate.name)
    }

    @Test
    fun pickMatchReportsNotFoundWhenNoTitleMatches() {
        val pick = LetterboxdImport.pickMatch(Film("Alpha", 2010), listOf(candidate("Beta", 2010), candidate("Gamma", 2010)))
        assertEquals(Status.NOT_FOUND, assertIs<Pick.Missing>(pick).status)
    }

    @Test
    fun pickMatchRejectsSameYearTitleThatIsOnlyAPrefix() {
        val pick = LetterboxdImport.pickMatch(Film("Carrie", 2026), listOf(candidate("Carrie the Cavity", 2026)))
        assertEquals(Status.NOT_FOUND, assertIs<Pick.Missing>(pick).status)
    }

    @Test
    fun pickMatchPrefersExactTitleOverSubtitledSameYearTitle() {
        val pick = LetterboxdImport.pickMatch(
            Film("Dunkirk", 2017),
            listOf(candidate("Dunkirk: The Real Story", 2017), candidate("Dunkirk", 2017), candidate("Operation Dunkirk", 2017)),
        )
        assertEquals("Dunkirk", assertIs<Pick.Found>(pick).candidate.name)
    }

    @Test
    fun pickMatchAcceptsSubtitleSeparator() {
        val pick = LetterboxdImport.pickMatch(Film("Wake Up Dead Man", 2025), listOf(candidate("Wake Up Dead Man: A Knives Out Mystery", 2025)))
        assertIs<Pick.Found>(pick)
    }

    @Test
    fun pickMatchReportsNotFoundWhenNoYearMatches() {
        val pick = LetterboxdImport.pickMatch(Film("Dune", 2021), listOf(candidate("Dune", 1984)))
        assertEquals(Status.NOT_FOUND, assertIs<Pick.Missing>(pick).status)
    }

    @Test
    fun pickMatchWithoutYearUsesTitleOrRefuses() {
        val pick = LetterboxdImport.pickMatch(Film("Heat", null), listOf(candidate("Heat", 1995), candidate("Heat", 2010)))
        assertTrue(pick is Pick.Missing)
        assertEquals(Status.AMBIGUOUS, assertIs<Pick.Missing>(pick).status)
    }
}

class LetterboxdWatchlistDateTest {

    @Test
    fun readsAddedDateFromWatchlistExport() {
        val file = kotlin.io.path.createTempFile(suffix = ".csv").toFile()
        try {
            file.writeText("Date,Name,Year,Letterboxd URI\n2026-01-12,Pulp Fiction,1994,https://boxd.it/1\n")
            val films = LetterboxdImport.parseCsv(file)
            assertEquals(java.time.LocalDate.of(2026, 1, 12), films.single().addedOn)
        } finally {
            file.delete()
        }
    }

    @Test
    fun missingOrBadDateIsUnknownNotAnError() {
        val file = kotlin.io.path.createTempFile(suffix = ".csv").toFile()
        try {
            file.writeText("Date,Name,Year,Letterboxd URI\nnot-a-date,Dune,2021,x\n")
            assertEquals(null, LetterboxdImport.parseCsv(file).single().addedOn)
        } finally {
            file.delete()
        }
    }
}
