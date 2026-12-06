package com.lagradost.cloudstream3.desktop.profile

import com.fasterxml.jackson.annotation.JsonIgnore
import com.lagradost.cloudstream3.TvType

enum class ProfileType { ADULT, KIDS }

/** Highest rating a kids profile may open; each level includes the ones below it. */
enum class RatingCeiling(val label: String, val description: String) {
    ALL_AGES("All ages", "G, TV-Y, TV-G, U"),
    KIDS_7("7+", "Adds PG, TV-Y7, TV-PG"),
    TEENS_13("13+", "Adds PG-13, TV-14, 12A");
}

data class ProfileAvatar(
    /** Index into the bundled avatar images; ignored when [customImagePath] is set. */
    val presetIndex: Int = 0,
    val customImagePath: String? = null,
)

data class ContentRestrictions(
    val ratingCeiling: RatingCeiling = RatingCeiling.KIDS_7,
    val allowedTypes: Set<String> = DEFAULT_KIDS_TYPES,
    /** Provider names a parent approved; empty means nothing is approved yet. */
    val allowedProviders: Set<String> = emptySet(),
    val allowUnrated: Boolean = false,
) {
    companion object {
        val DEFAULT_KIDS_TYPES = setOf(
            TvType.Movie.name,
            TvType.TvSeries.name,
            TvType.Cartoon.name,
            TvType.Anime.name,
            TvType.Documentary.name,
        )
    }
}

/**
 * Profile metadata only. PIN material lives in the Keychain via [ProfileAuthService];
 * [hasPin] just tells the UI whether to ask for one.
 */
data class UserProfile(
    val id: String,
    val name: String,
    val avatar: ProfileAvatar = ProfileAvatar(),
    val type: ProfileType = ProfileType.ADULT,
    val hasPin: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val restrictions: ContentRestrictions = ContentRestrictions(),
) {
    @get:JsonIgnore
    val isKids: Boolean get() = type == ProfileType.KIDS
}
