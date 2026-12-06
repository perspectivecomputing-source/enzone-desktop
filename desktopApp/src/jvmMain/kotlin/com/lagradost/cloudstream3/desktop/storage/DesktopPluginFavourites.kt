package com.lagradost.cloudstream3.desktop.storage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plugin favourites for desktop Extensions — same identity as mobile:
 * `repositoryUrl::internalName`.
 */
object DesktopPluginFavourites {
    const val FAV_REPOSITORY_NAME = "Fav"
    /** Virtual open-id for the Fav repo (not a real repository URL/name). */
    const val FAV_REPOSITORY_ID = "enzone://favourites"
    private const val KEY = "plugin_favourites"

    private val _keys = MutableStateFlow(load())
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    fun favouriteKey(repositoryUrl: String, internalName: String): String =
        "$repositoryUrl::$internalName"

    fun isFavourite(repositoryUrl: String, internalName: String): Boolean =
        _keys.value.contains(favouriteKey(repositoryUrl, internalName))

    fun isFavouriteKey(key: String): Boolean = _keys.value.contains(key)

    /** Returns true if now favourited. */
    fun toggle(repositoryUrl: String, internalName: String): Boolean {
        val key = favouriteKey(repositoryUrl, internalName)
        val current = _keys.value.toMutableSet()
        val nowFavourite = if (current.contains(key)) {
            current.remove(key)
            false
        } else {
            current.add(key)
            true
        }
        _keys.value = current
        DesktopDataStore.setKey(KEY, current.toList())
        return nowFavourite
    }

    fun count(): Int = _keys.value.size

    private fun load(): Set<String> {
        val list = DesktopDataStore.getKey<List<String>>(KEY) ?: return emptySet()
        return list.toSet()
    }
}
