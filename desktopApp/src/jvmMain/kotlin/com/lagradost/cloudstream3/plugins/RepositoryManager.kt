package com.lagradost.cloudstream3.plugins

import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData

/**
 * Stub for Android's RepositoryManager class.
 * Aggregator plugins (like MegaProvider) call this to inject repositories.
 */
object RepositoryManager {

    suspend fun addRepository(repository: RepositoryData) {
        val icon = repository.iconUrl?.trim()?.takeIf { it.isNotEmpty() }
        val normalized = RepositoryData(icon, repository.name, repository.url)
        println("RepositoryManager: add ${normalized.name} (${normalized.url})")
        DesktopRepositoryManager.saveRepository(normalized)
    }

    suspend fun parseRepository(url: String): Repository? {
        val repo = DesktopRepositoryManager.fetchRepository(url) ?: return null
        return Repository(
            iconUrl = repo.iconUrl,
            name = repo.name,
            description = repo.description,
            manifestVersion = repo.manifestVersion,
            pluginLists = repo.pluginLists
        )
    }

    fun getRepositories(): Array<RepositoryData> {
        return DesktopRepositoryManager.getSavedRepositories().toTypedArray()
    }
}

/**
 * Android's internal Repository object used by RepositoryManager
 */
data class Repository(
    val iconUrl: String?,
    val name: String,
    val description: String?,
    val manifestVersion: Int,
    val pluginLists: List<String>
)
