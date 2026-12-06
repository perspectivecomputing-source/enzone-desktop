package com.lagradost.cloudstream3.desktop.storage

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.ProviderType
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.desktop.profile.ContentPolicy

enum class LibraryStatus(val id: String, val label: String) {
    PLANTOWATCH("PLANTOWATCH", "Plan to Watch"),
    WATCHING("WATCHING", "Watching"),
    COMPLETED("COMPLETED", "Completed");

    companion object {
        /**
         * Unknown ids fall back to [WATCHING]. This also covers bookmarks saved with the removed
         * ONHOLD/DROPPED statuses, which now show as Watching without a data migration.
         */
        fun fromId(id: String?): LibraryStatus =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: WATCHING
    }
}

/**
 * Desktop preference keys + helpers (local-only, JSON via [DesktopDataStore]).
 */
object DesktopSettings {
    const val PREFERRED_PLAYER = "preferred_player"
    const val NSFW_ENABLED = "enable_nsfw_on_providers"
    const val PROVIDER_LANGUAGES = "provider_languages"
    const val PREFERRED_MEDIA = "preferred_media_types"
    const val AUTO_UPDATE_PLUGINS = "auto_update_plugins"
    const val SEARCH_HISTORY = "search_history"
    const val SELECTED_PROVIDER = "preferred_provider_name"

    val mediaTypeOptions = listOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.Anime,
        TvType.Cartoon,
        TvType.AsianDrama,
        TvType.Documentary,
        TvType.Live,
        TvType.Torrent,
        TvType.NSFW
    )

    fun preferredPlayer(): String =
        DesktopDataStore.getKey<String>(PREFERRED_PLAYER) ?: "mpv"

    fun setPreferredPlayer(player: String) {
        DesktopDataStore.setKey(PREFERRED_PLAYER, player)
    }

    /** Always false in a kids profile, whatever the stored toggle says. */
    fun nsfwEnabled(): Boolean =
        !ContentPolicy.isKidsActive() && (DesktopDataStore.getKey<Boolean>(NSFW_ENABLED) ?: false)

    fun setNsfwEnabled(enabled: Boolean) {
        DesktopDataStore.setKey(NSFW_ENABLED, enabled)
    }

    fun providerLanguages(): Set<String> =
        DesktopDataStore.getKey<List<String>>(PROVIDER_LANGUAGES)?.toSet() ?: emptySet()

    fun setProviderLanguages(langs: Set<String>) {
        DesktopDataStore.setKey(PROVIDER_LANGUAGES, langs.toList().sorted())
    }

    fun preferredMediaTypes(): Set<String> =
        DesktopDataStore.getKey<List<String>>(PREFERRED_MEDIA)?.toSet() ?: emptySet()

    fun setPreferredMediaTypes(types: Set<String>) {
        DesktopDataStore.setKey(PREFERRED_MEDIA, types.toList().sorted())
    }

    fun autoUpdatePlugins(): Boolean =
        DesktopDataStore.getKey<Boolean>(AUTO_UPDATE_PLUGINS) ?: true

    fun setAutoUpdatePlugins(enabled: Boolean) {
        DesktopDataStore.setKey(AUTO_UPDATE_PLUGINS, enabled)
    }

    /** Automatic backups to ~/enzone/backup. On unless the user turns it off. Shared by all profiles. */
    fun autoBackup(): Boolean =
        DesktopDataStore.getKey<Boolean>(DataStoreKeys.AUTO_BACKUP) ?: true

    fun setAutoBackup(enabled: Boolean) {
        DesktopDataStore.setKey(DataStoreKeys.AUTO_BACKUP, enabled)
    }

    fun searchHistory(): List<String> =
        DesktopDataStore.getKey<List<String>>(SEARCH_HISTORY) ?: emptyList()

    fun addSearchQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val next = (listOf(q) + searchHistory().filterNot { it.equals(q, ignoreCase = true) })
            .take(20)
        DesktopDataStore.setKey(SEARCH_HISTORY, next)
    }

    fun clearSearchHistory() {
        DesktopDataStore.removeKey(SEARCH_HISTORY)
    }

    fun MainAPI.isRealProvider(): Boolean {
        if (name == "NONE" || name == "None") return false
        if (providerType == ProviderType.MetaProvider) return false
        return true
    }

    /**
     * Per-result gate for search results and Home rows. Search results carry no rating,
     * so this only checks the item type; ratings are checked on the details page.
     */
    fun SearchResponse.passesContentFilters(): Boolean {
        if (!ContentPolicy.allowsType(type)) return false
        if (type == TvType.NSFW) return nsfwEnabled()
        return true
    }

    fun MainAPI.matchesFilters(): Boolean {
        if (!isRealProvider()) return false

        val langs = providerLanguages()
        if (langs.isNotEmpty() && lang !in langs) return false

        val media = preferredMediaTypes()
        val types = supportedTypes
        if (media.isNotEmpty()) {
            if (types.none { it.name in media }) return false
        }

        if (!nsfwEnabled()) {
            if (types.isNotEmpty() && types.all { it == TvType.NSFW }) return false
            if (TvType.NSFW.name in media) {
                // NSFW media selected but master toggle off → still hide NSFW-only
                if (types.all { it == TvType.NSFW }) return false
            }
        }

        return true
    }
}
