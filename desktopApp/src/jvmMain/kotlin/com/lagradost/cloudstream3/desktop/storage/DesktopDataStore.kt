package com.lagradost.cloudstream3.desktop.storage

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class DesktopBookmark(
    val id: String, // E.g., "${apiName}_${url.hashCode()}"
    val name: String,
    val url: String,
    val apiName: String,
    val posterUrl: String?,
    val status: String = LibraryStatus.WATCHING.id,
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
    val updateTime: Long = System.currentTimeMillis()
)

object DesktopDataStore {
    @PublishedApi internal val mapper: ObjectMapper = jacksonObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private val appDataDir = PlatformPaths.appDataDir
    private val dataFile = File(PlatformPaths.dataDir, "datastore.json")

    // In-memory cache of the JSON map
    @PublishedApi internal val cache = ConcurrentHashMap<String, String>()

    init {
        if (!dataFile.exists()) {
            dataFile.writeText("{}")
        } else {
            try {
                val map: Map<String, String> = mapper.readValue(dataFile)
                cache.putAll(map)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun saveToFile() {
        try {
            mapper.writeValue(dataFile, cache)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun <T> setKey(key: String, value: T) {
        try {
            val json = mapper.writeValueAsString(value)
            cache[key] = json
            saveToFile()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun <T> getKey(key: String, clazz: Class<T>): T? {
        val json = cache[key] ?: return null
        return try {
            mapper.readValue(json, clazz)
        } catch (e: Exception) {
            null
        }
    }
    
    inline fun <reified T> getKey(key: String): T? {
        val json = cache[key] ?: return null
        return try {
            mapper.readValue(json)
        } catch (e: Exception) {
            null
        }
    }

    fun removeKey(key: String) {
        if (cache.remove(key) != null) {
            saveToFile()
        }
    }

    // --- Bookmarks Logic ---

    private const val BOOKMARKS_KEY = "user_bookmarks"

    fun getBookmarks(): List<DesktopBookmark> {
        val json = cache[BOOKMARKS_KEY] ?: return emptyList()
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
        current.add(bookmark)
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
            current[idx] = current[idx].copy(status = status.id)
            setKey(BOOKMARKS_KEY, current)
        }
    }

    fun getBookmarksByStatus(status: LibraryStatus?): List<DesktopBookmark> {
        val all = getBookmarks()
        return if (status == null) all
        else all.filter { LibraryStatus.fromId(it.status) == status }
    }

    // --- Watch History Logic ---

    private const val WATCH_HISTORY_KEY = "user_watch_history"

    fun getAllWatchHistory(): List<WatchHistory> {
        val json = cache[WATCH_HISTORY_KEY] ?: return emptyList()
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
        // 95% completion rule (matches Android GeneratorPlayer.getPos / DataStoreHelper)
        val finalPosition = if (history.duration > 0 && (history.position * 100 / history.duration) >= 95) {
            0L
        } else {
            history.position
        }
        
        val newHistory = history.copy(position = finalPosition, updateTime = System.currentTimeMillis())
        
        val current = getAllWatchHistory().toMutableList()
        current.removeAll { it.parentId == history.parentId }
        current.add(newHistory)
        setKey(WATCH_HISTORY_KEY, current)
    }

    fun getLastWatched(parentId: String): WatchHistory? {
        return getAllWatchHistory().find { it.parentId == parentId }
    }

    // --- Backup / cache ---

    fun exportBackup(target: File): Boolean {
        return try {
            target.parentFile?.mkdirs()
            mapper.writerWithDefaultPrettyPrinter().writeValue(target, cache.toSortedMap())
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun importBackup(source: File): Boolean {
        return try {
            val map: Map<String, String> = mapper.readValue(source)
            cache.clear()
            cache.putAll(map)
            saveToFile()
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
