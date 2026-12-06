package com.lagradost.cloudstream3.desktop.storage

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.io.File

data class DesktopBookmark(
    val id: String, // E.g., "${apiName}_${url.hashCode()}"
    val name: String,
    val url: String,
    val apiName: String,
    val posterUrl: String?,
    val status: String = LibraryStatus.WATCHING.id,
    // When the bookmark was added or its status last changed (epoch millis). 0 means unknown,
    // which happens for entries saved before this field existed. addBookmark/setBookmarkStatus stamp it.
    val updatedAt: Long = 0L,
)

data class WatchHistory(
    val parentId: String, // E.g., "${apiName}_${showUrl.hashCode()}"
    val showName: String,
    val showUrl: String,
    val apiName: String,
    val posterUrl: String?,
    
    val episode: Int?, // Episode number, or null if it's a movie
    val season: Int?, // Season number, or null if it's a movie
    val episodeId: String?, // The specific URL/ID of the episode, useful for resuming
    
    val position: Long, // watched time in seconds
    val duration: Long, // total duration in seconds
    val updateTime: Long = System.currentTimeMillis(),
    // Set from the last save: true when that viewing passed 85%. Kept separately because
    // position is cleared at 95% for Continue Watching.
    val completed: Boolean = false,
)

/**
 * Newest first by [DesktopBookmark.updatedAt]. Ties (same added date, or legacy entries with no
 * timestamp) fall back to list position, where a later entry was added later.
 */
internal fun newestFirst(bookmarks: List<DesktopBookmark>): List<DesktopBookmark> =
    bookmarks.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<DesktopBookmark>> { it.value.updatedAt }
                .thenByDescending { it.index }
        )
        .map { it.value }

object DesktopDataStore {
    @PublishedApi internal val mapper: ObjectMapper = JsonKeyStore.mapper

    /** Keys shared by every profile; everything else belongs to the signed-in profile. */
    val GLOBAL_KEYS: Set<String> = DataStoreKeys.GLOBAL

    private val globalStore = JsonKeyStore(File(PlatformPaths.dataDir, "datastore.json"))

    /**
     * Re-reads the global file. A restore rewrites it on disk, and the copy already in memory
     * would otherwise overwrite the restored file on the next save.
     */
    fun reloadGlobalFromDisk() = globalStore.reload()

    @Volatile private var profileStore = JsonKeyStore(null)

    /** Routes profile-scoped keys to [store]; null means no profile is signed in. */
    fun attachProfileStore(store: JsonKeyStore?) {
        profileStore = store ?: JsonKeyStore(null)
    }

    /** Pre-profile data (single-user installs) still sitting in the global file. */
    fun legacyProfileData(): Map<String, String> =
        globalStore.values.filterKeys { it !in GLOBAL_KEYS }

    fun clearLegacyProfileData() {
        val keep = globalStore.values.filterKeys { it in GLOBAL_KEYS }
        globalStore.replaceAll(keep)
    }

    @PublishedApi internal fun storeFor(key: String): JsonKeyStore =
        if (key in GLOBAL_KEYS) globalStore else profileStore

    fun <T> setKey(key: String, value: T) {
        try {
            storeFor(key).put(key, mapper.writeValueAsString(value))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun <T> getKey(key: String, clazz: Class<T>): T? {
        val json = storeFor(key).get(key) ?: return null
        return try {
            mapper.readValue(json, clazz)
        } catch (e: Exception) {
            null
        }
    }

    inline fun <reified T> getKey(key: String): T? {
        val json = storeFor(key).get(key) ?: return null
        return try {
            mapper.readValue(json)
        } catch (e: Exception) {
            null
        }
    }

    fun removeKey(key: String) {
        storeFor(key).remove(key)
    }

    // --- Bookmarks Logic ---

    private const val BOOKMARKS_KEY = "user_bookmarks"

    fun getBookmarks(): List<DesktopBookmark> {
        val json = storeFor(BOOKMARKS_KEY).get(BOOKMARKS_KEY) ?: return emptyList()
        return try {
            mapper.readValue(json, object : TypeReference<List<DesktopBookmark>>() {})
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addBookmark(bookmark: DesktopBookmark) {
        val current = getBookmarks().toMutableList()
        // Remove if already exists to update it
        current.removeAll { it.id == bookmark.id }
        // Callers may pass a real added date (Letterboxd import); otherwise it's added now.
        val stamped = if (bookmark.updatedAt > 0) bookmark else bookmark.copy(updatedAt = System.currentTimeMillis())
        current.add(stamped)
        setKey(BOOKMARKS_KEY, current)
    }

    fun removeBookmark(id: String) {
        val current = getBookmarks().toMutableList()
        current.removeAll { it.id == id }
        setKey(BOOKMARKS_KEY, current)
    }
    
    fun isBookmarked(id: String): Boolean {
        return getBookmarks().any { it.id == id }
    }

    fun getBookmark(id: String): DesktopBookmark? =
        getBookmarks().find { it.id == id }

    fun setBookmarkStatus(id: String, status: LibraryStatus) {
        val current = getBookmarks().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = current[idx].copy(status = status.id, updatedAt = System.currentTimeMillis())
            setKey(BOOKMARKS_KEY, current)
        }
    }

    fun getBookmarksByStatus(status: LibraryStatus?): List<DesktopBookmark> {
        val all = getBookmarks()
        if (status == null) return all
        val filtered = all.withIndex().filter { LibraryStatus.fromId(it.value.status) == status }
        return if (status == LibraryStatus.PLANTOWATCH) newestFirst(filtered.map { it.value })
        else filtered.map { it.value }
    }

    // --- Watch History Logic ---

    private const val WATCH_HISTORY_KEY = "user_watch_history"

    fun getAllWatchHistory(): List<WatchHistory> {
        val json = storeFor(WATCH_HISTORY_KEY).get(WATCH_HISTORY_KEY) ?: return emptyList()
        return try {
            mapper.readValue(json, object : TypeReference<List<WatchHistory>>() {})
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clearAllWatchHistory() {
        removeKey(WATCH_HISTORY_KEY)
    }

    fun removeWatchHistory(parentId: String) {
        val current = getAllWatchHistory().toMutableList()
        val removed = current.removeIf { it.parentId == parentId }
        if (removed) {
            setKey(WATCH_HISTORY_KEY, current)
        }
    }

    /**
     * Unique resume key per show/episode (Android stores position per episode id).
     */
    fun watchHistoryId(
        apiName: String,
        showUrl: String,
        season: Int? = null,
        episode: Int? = null,
        episodeData: String? = null
    ): String {
        val base = "${apiName}_${showUrl.hashCode()}"
        return if (season != null || episode != null || !episodeData.isNullOrBlank()) {
            "${base}_s${season ?: 0}_e${episode ?: 0}_${episodeData?.hashCode() ?: 0}"
        } else {
            base
        }
    }

    fun setLastWatched(history: WatchHistory) {
        val completed = WatchStatusSync.isCompleted(history.position, history.duration)
        // 95% completion rule (matches Android GeneratorPlayer.getPos / DataStoreHelper)
        val finalPosition = if (history.duration > 0 && (history.position * 100 / history.duration) >= 95) {
            0L
        } else {
            history.position
        }

        val newHistory = history.copy(
            position = finalPosition,
            completed = completed,
            updateTime = System.currentTimeMillis(),
        )

        val current = getAllWatchHistory().toMutableList()
        current.removeAll { it.parentId == history.parentId }
        current.add(newHistory)
        setKey(WATCH_HISTORY_KEY, current)

        WatchStatusSync.onProgress(newHistory)
    }

    fun getLastWatched(parentId: String): WatchHistory? {
        return getAllWatchHistory().find { it.parentId == parentId }
    }

    // --- Backup / cache ---

    /** Exports the signed-in profile's data only; other profiles stay private. */
    fun exportBackup(target: File): Boolean {
        return try {
            target.parentFile?.mkdirs()
            mapper.writerWithDefaultPrettyPrinter().writeValue(target, profileStore.values.toSortedMap())
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun importBackup(source: File): Boolean {
        return try {
            val map: Map<String, String> = mapper.readValue(source)
            profileStore.replaceAll(map.filterKeys { it !in GLOBAL_KEYS })
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun clearCacheDir(): Int {
        val root = PlatformPaths.cacheDir
        if (!root.exists()) return 0
        var removed = 0
        root.walkBottomUp().forEach { file ->
            if (file != root && file.delete()) removed++
        }
        return removed
    }

    fun revealInFinder(file: File) {
        try {
            if (!file.exists()) file.mkdirs()
            when (PlatformPaths.currentOS) {
                PlatformPaths.OS.MACOS -> Runtime.getRuntime().exec(arrayOf("open", file.absolutePath))
                PlatformPaths.OS.WINDOWS -> Runtime.getRuntime().exec(arrayOf("explorer.exe", file.absolutePath))
                else -> Runtime.getRuntime().exec(arrayOf("xdg-open", file.absolutePath))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
