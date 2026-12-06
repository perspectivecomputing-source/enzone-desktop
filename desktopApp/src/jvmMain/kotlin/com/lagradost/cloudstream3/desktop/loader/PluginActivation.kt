package com.lagradost.cloudstream3.desktop.loader

import com.lagradost.cloudstream3.desktop.repo.ProfileExtensions
import java.io.File

/**
 * Makes the loaded plugins match the active profile's enabled set.
 * Plugins the profile doesn't enable are unloaded (their providers disappear);
 * enabled ones that aren't loaded yet are loaded. Safe to call repeatedly.
 */
object PluginActivation {

    @Synchronized
    fun apply(): Int {
        val wanted: Set<String> = ProfileExtensions.enabled()
            .map { ProfileExtensions.jarFor(it).absolutePath }
            .filter { File(it).exists() }
            .toSet()

        ExtensionLoader.loadedPaths()
            .filter { it !in wanted }
            .forEach { ExtensionLoader.unloadPlugin(it) }

        var loaded = 0
        wanted.filterNot { ExtensionLoader.isPluginLoaded(it) }.forEach { path ->
            try {
                ExtensionLoader.loadAndInit(File(path))
                loaded++
            } catch (e: Throwable) {
                println("Failed to load plugin ${File(path).name}: ${e.message}")
            }
        }
        return loaded
    }
}
