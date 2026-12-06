package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.TvType

/** Maps provider rating strings ("PG-13", "US: TV-14", "Rated R", "13+") onto [RatingCeiling] levels. */
object RatingScale {
    /** Ordinal of [RatingCeiling]; [ADULT] is above every ceiling. */
    const val ADULT = 3

    private val levels: Map<String, Int> = buildMap {
        listOf("G", "TV-Y", "TV-G", "U", "UK-U", "E", "ALL", "AL").forEach { put(it, 0) }
        listOf("PG", "TV-Y7", "TV-Y7-FV", "TV-PG", "UK-PG").forEach { put(it, 1) }
        listOf("PG-13", "TV-14", "12A", "UA", "U/A", "UK-12A").forEach { put(it, 2) }
        listOf("R", "NC-17", "TV-MA", "X", "A", "M", "MA15+", "R18", "R18+", "UK-15", "UK-18").forEach { put(it, ADULT) }
    }

    private val countryPrefix = Regex("^[A-Z]{2}\\s*:\\s*")
    private val numeric = Regex("^(\\d{1,2})\\+?$")

    /** Null when the rating is missing or unrecognised. */
    fun levelOf(rating: String?): Int? {
        if (rating.isNullOrBlank()) return null
        var r = rating.trim().uppercase()
        r = r.removePrefix("RATED").trim()
        r = countryPrefix.replace(r, "")
        r = r.replace(" ", "")
        levels[r]?.let { return it }
        numeric.matchEntire(r)?.let { match ->
            val age = match.groupValues[1].toInt()
            return when {
                age <= 3 -> 0
                age <= 7 -> 1
                age <= 14 -> 2
                else -> ADULT
            }
        }
        return null
    }
}

fun ContentRestrictions.allowsProvider(name: String): Boolean = name in allowedProviders

/** Unknown types pass here; the details page re-checks once the full item is loaded. */
fun ContentRestrictions.allowsType(type: TvType?): Boolean {
    if (type == null) return true
    if (type == TvType.NSFW) return false
    return type.name in allowedTypes
}

fun ContentRestrictions.allowsRating(rating: String?): Boolean {
    val level = RatingScale.levelOf(rating) ?: return allowUnrated
    return level <= ratingCeiling.ordinal
}

/** Restrictions of the signed-in profile; adult profiles are unrestricted. */
object ContentPolicy {
    private val restrictions: ContentRestrictions?
        get() = Profiles.manager.active.value?.takeIf { it.isKids }?.restrictions

    fun isKidsActive(): Boolean = restrictions != null

    fun allowsProvider(name: String): Boolean = restrictions?.allowsProvider(name) ?: true
    fun allowsType(type: TvType?): Boolean = restrictions?.allowsType(type) ?: true
    fun allowsRating(rating: String?): Boolean = restrictions?.allowsRating(rating) ?: true
}
