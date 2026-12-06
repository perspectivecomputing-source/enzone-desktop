package com.lagradost.cloudstream3.desktop.library

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.desktop.storage.DesktopBookmark
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.LibraryStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * Imports a Letterboxd data-export `watchlist.csv` into the active profile's "Plan to Watch".
 *
 * Each film is resolved through the built-in MultiMovie provider (TMDB-backed), so the saved
 * entries play through whichever extensions the active profile has enabled. Only films with
 * an unambiguous match are added; the rest are reported so the user can search for them.
 */
object LetterboxdImport {
    const val PROVIDER_NAME = "MultiMovie"
    private const val PARALLEL_SEARCHES = 4

    /** [addedOn] is the watchlist Date column: when the film was added on Letterboxd. */
    data class Film(val name: String, val year: Int?, val addedOn: LocalDate? = null)

    data class Candidate(val name: String, val year: Int?, val url: String, val posterUrl: String?)

    enum class Status { ADDED, ALREADY_IN_LIBRARY, NOT_FOUND, AMBIGUOUS, FAILED }

    data class Outcome(val film: Film, val status: Status, val matchedName: String? = null)

    internal sealed interface Pick {
        data class Found(val candidate: Candidate) : Pick
        data class Missing(val status: Status) : Pick
    }

    /** Reads Name and Year columns from a Letterboxd export. Throws if the header doesn't fit. */
    fun parseCsv(file: File): List<Film> {
        val rows = parseRows(file.readText().removePrefix("\uFEFF"))
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }
        val nameIdx = header.indexOf("name")
        val yearIdx = header.indexOf("year")
        val dateIdx = header.indexOf("date")
        require(nameIdx >= 0 && yearIdx >= 0) {
            "This isn't a Letterboxd watchlist.csv. It needs Name and Year columns."
        }
        return rows.drop(1).mapNotNull { row ->
            val name = row.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isEmpty()) {
                null
            } else {
                Film(
                    name = name,
                    year = row.getOrNull(yearIdx)?.trim()?.toIntOrNull(),
                    addedOn = if (dateIdx >= 0) parseDate(row.getOrNull(dateIdx)) else null,
                )
            }
        }
    }

    /** Letterboxd writes ISO dates (2026-01-12). Anything else is treated as unknown. */
    private fun parseDate(raw: String?): LocalDate? =
        raw?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** RFC 4180 parsing: quoted fields may contain commas, line breaks and doubled quotes. */
    internal fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0

        fun endRow() {
            row.add(field.toString())
            field.clear()
            if (row.any { it.isNotEmpty() }) rows.add(row)
            row = mutableListOf()
        }

        while (i < text.length) {
            val c = text[i]
            when {
                quoted -> when {
                    c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                    c == '"' -> quoted = false
                    else -> field.append(c)
                }
                c == '"' -> quoted = true
                c == ',' -> { row.add(field.toString()); field.clear() }
                c == '\r' || c == '\n' -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    endRow()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    internal fun normalize(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

    /**
     * True when the candidate is this film. TMDB often adds a subtitle ("Dune" -> "Dune: Part One"),
     * so a subtitle separator counts. A bare prefix doesn't: "Carrie" must not match "Carrie the Cavity".
     */
    internal fun isSameTitle(filmName: String, candidateName: String): Boolean {
        if (normalize(filmName) == normalize(candidateName)) return true
        return SUBTITLE_SEPARATORS.any { candidateName.startsWith(filmName + it, ignoreCase = true) }
    }

    private val SUBTITLE_SEPARATORS = listOf(": ", " - ", " – ")

    /**
     * Picks the one candidate that is this film. Year must match when the export has one, and the
     * title must match. Several title matches are ambiguous, and no title match is reported as not found.
     */
    internal fun pickMatch(film: Film, candidates: List<Candidate>): Pick {
        val sameYear = candidates.filter { film.year == null || it.year == film.year }
        // An exact title beats a subtitled one: "Dunkirk" should win over "Dunkirk: The Real Story".
        val exact = sameYear.filter { normalize(it.name) == normalize(film.name) }
        val pool = exact.ifEmpty { sameYear.filter { isSameTitle(film.name, it.name) } }
        return when (pool.size) {
            0 -> Pick.Missing(Status.NOT_FOUND)
            1 -> Pick.Found(pool.first())
            else -> Pick.Missing(Status.AMBIGUOUS)
        }
    }

    /** Drops unlinked placeholders for a title once a real source has been saved for it. */
    fun removePlaceholdersFor(title: String) {
        val wanted = normalize(title)
        DesktopDataStore.getBookmarks()
            .filter { it.apiName == PROVIDER_NAME && normalize(it.name) == wanted }
            .forEach { DesktopDataStore.removeBookmark(it.id) }
    }

    /**
     * Resolves every film, then saves the matches. Searches run in parallel; saves run one at a
     * time afterwards, because the datastore's read-then-write isn't safe to run concurrently.
     */
    suspend fun import(films: List<Film>, onProgress: (done: Int, total: Int) -> Unit): List<Outcome> {
        val provider = APIHolder.getApiFromNameNull(PROVIDER_NAME)
            ?: error("The $PROVIDER_NAME provider isn't loaded, so films can't be matched.")

        val limit = Semaphore(PARALLEL_SEARCHES)
        val done = AtomicInteger(0)
        val picks: List<Pair<Film, Pick>> = coroutineScope {
            films.map { film ->
                async {
                    limit.withPermit {
                        val pick = try {
                            val candidates = provider.search(film.name, 1)?.items.orEmpty()
                                .filterIsInstance<MovieSearchResponse>()
                                .map { Candidate(it.name, it.year, it.url, it.posterUrl) }
                            pickMatch(film, candidates)
                        } catch (e: Exception) {
                            Pick.Missing(Status.FAILED)
                        }
                        onProgress(done.incrementAndGet(), films.size)
                        film to pick
                    }
                }
            }.awaitAll()
        }

        val seenIds = mutableSetOf<String>()
        // Titles already in the library, from any source, so re-importing doesn't add a second copy.
        val libraryTitles = DesktopDataStore.getBookmarks().map { normalize(it.name) }.toSet()
        return picks.map { (film, pick) ->
            when (pick) {
                is Pick.Missing -> Outcome(film, pick.status)
                is Pick.Found -> {
                    val candidate = pick.candidate
                    val id = "${provider.name}_${candidate.url.hashCode()}"
                    val alreadyHere = DesktopDataStore.getBookmark(id) != null || normalize(candidate.name) in libraryTitles
                    if (!seenIds.add(id) || alreadyHere) {
                        Outcome(film, Status.ALREADY_IN_LIBRARY, candidate.name)
                    } else {
                        DesktopDataStore.addBookmark(
                            DesktopBookmark(
                                id = id,
                                name = candidate.name,
                                url = candidate.url,
                                apiName = provider.name,
                                posterUrl = candidate.posterUrl,
                                status = LibraryStatus.PLANTOWATCH.id,
                                // Start of the day it was added on Letterboxd; 0 falls back to now.
                                updatedAt = film.addedOn
                                    ?.atStartOfDay(ZoneId.systemDefault())
                                    ?.toInstant()?.toEpochMilli() ?: 0L,
                            )
                        )
                        Outcome(film, Status.ADDED, candidate.name)
                    }
                }
            }
        }
    }
}
