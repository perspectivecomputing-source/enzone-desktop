package com.lagradost.cloudstream3.desktop.storage

import com.lagradost.cloudstream3.Episode

/**
 * Keeps library status in step with playback.
 *
 * - Anything being watched is "Watching", and gets a library entry if it doesn't have one.
 * - A movie is "Completed" once it passes 85%.
 * - A show is "Completed" once every episode the Details page lists has passed 85%.
 *
 * Playback doesn't know a show's full episode list, so the Details page saves it through
 * [rememberEpisodes] when the show opens.
 */
object WatchStatusSync {
    const val COMPLETION_PERCENT = 85

    /** Strictly more than 85%, as specified. */
    fun isCompleted(position: Long, duration: Long): Boolean =
        duration > 0 && position * 100 > duration * COMPLETION_PERCENT

    /** Pure rule: a show is finished only if it lists episodes and every one of them is completed. */
    fun showFinished(episodeKeys: List<String>, completedKeys: Set<String>): Boolean =
        episodeKeys.isNotEmpty() && episodeKeys.all { it in completedKeys }

    fun episodeKey(season: Int?, episode: Int?): String = "${season ?: 0}x${episode ?: 0}"

    private fun episodesStoreKey(bookmarkId: String) = "episodes_$bookmarkId"

    fun bookmarkIdFor(apiName: String, showUrl: String): String = "${apiName}_${showUrl.hashCode()}"

    /** Called from the Details page so playback can later tell when a show is fully watched. */
    fun rememberEpisodes(apiName: String, showUrl: String, episodes: List<Episode>) {
        val keys = episodes.map { episodeKey(it.season, it.episode) }.distinct()
        DesktopDataStore.setKey(episodesStoreKey(bookmarkIdFor(apiName, showUrl)), keys)
    }

    /** Called after every progress save. Updates the title's library status. */
    fun onProgress(history: WatchHistory) {
        val bookmarkId = bookmarkIdFor(history.apiName, history.showUrl)
        val isMovie = history.season == null && history.episode == null
        val status = when {
            isMovie && history.completed -> LibraryStatus.COMPLETED
            isMovie -> LibraryStatus.WATCHING
            showFinished(bookmarkId, history) -> LibraryStatus.COMPLETED
            else -> LibraryStatus.WATCHING
        }
        applyStatus(bookmarkId, history, status)
    }

    private fun showFinished(bookmarkId: String, latest: WatchHistory): Boolean {
        val listed = DesktopDataStore.getKey<List<String>>(episodesStoreKey(bookmarkId)).orEmpty()
        if (listed.isEmpty()) return false
        val completed = DesktopDataStore.getAllWatchHistory()
            .filter { it.apiName == latest.apiName && it.showUrl == latest.showUrl && it.completed }
            .map { episodeKey(it.season, it.episode) }
            .toSet()
        return showFinished(listed, completed)
    }

    private fun applyStatus(bookmarkId: String, history: WatchHistory, status: LibraryStatus) {
        val existing = DesktopDataStore.getBookmark(bookmarkId)
        when {
            existing == null -> DesktopDataStore.addBookmark(
                DesktopBookmark(
                    id = bookmarkId,
                    name = history.showName,
                    url = history.showUrl,
                    apiName = history.apiName,
                    posterUrl = history.posterUrl,
                    status = status.id,
                )
            )
            existing.status != status.id -> DesktopDataStore.setBookmarkStatus(bookmarkId, status)
        }
    }
}
