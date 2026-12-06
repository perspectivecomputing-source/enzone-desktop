package com.lagradost.cloudstream3.desktop.repo

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.loader.PluginActivation
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.profile.ProfileRepository
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import java.io.File

/**
 * Per-profile extension state.
 *
 * Jar files are stored once in the shared Extensions folder. What belongs to a profile is
 * only (a) which jars it has enabled and (b) which repositories it lists. Both live in the
 * profile's own datastore, so switching profiles switches the installed set.
 *
 * Enabled entries are paths relative to the Extensions folder, e.g. `RepoName/plugin.jar`.
 */
object ProfileExtensions {
    const val ENABLED_KEY = "enabled_plugins"
    const val REPOS_KEY = "saved_repos"
    private const val MIGRATED_KEY = "extensions_scoped_v1"

    val extensionsDir: File get() = PlatformPaths.extensionsDir

    fun repoDirName(repoName: String): String = repoName.replace(Regex("[^a-zA-Z0-9.-]"), "_")

    fun relativePath(repoName: String, internalName: String): String =
        "${repoDirName(repoName)}/$internalName.jar"

    fun jarFor(relativePath: String): File = File(extensionsDir, relativePath)

    fun relativeOf(file: File): String = file.relativeTo(extensionsDir).invariantSeparatorsPath

    // ---- active profile -------------------------------------------------------------

    fun enabled(): Set<String> =
        DesktopDataStore.getKey<List<String>>(ENABLED_KEY)?.toSet() ?: emptySet()

    fun isEnabled(relativePath: String): Boolean = relativePath in enabled()

    fun install(relativePath: String) {
        DesktopDataStore.setKey(ENABLED_KEY, (enabled() + relativePath).sorted())
    }

    /** Disables the given jars for the active profile, reloads plugins, and deletes files nobody uses. */
    fun uninstall(relativePaths: Collection<String>): Int {
        DesktopDataStore.setKey(ENABLED_KEY, (enabled() - relativePaths.toSet()).sorted())
        PluginActivation.apply()
        return collectOrphans()
    }

    // ---- across profiles ------------------------------------------------------------

    private fun storeOf(profileId: String): JsonKeyStore =
        JsonKeyStore(File(Profiles.manager.profileDir(profileId), "datastore.json"))

    /** Enabled jars of every profile. A file in this set must not be deleted. */
    fun enabledAcrossProfiles(): Set<String> =
        Profiles.manager.profiles.value.flatMap { profile ->
            storeOf(profile.id).get(ENABLED_KEY)
                ?.let { JsonKeyStore.mapper.readValue<List<String>>(it) }
                .orEmpty()
        }.toSet()

    /** Repositories listed by any profile, de-duplicated by URL. Used by the background updater. */
    fun repositoriesAcrossProfiles(): List<RepositoryData> =
        Profiles.manager.profiles.value.flatMap { profile ->
            storeOf(profile.id).get(REPOS_KEY)
                ?.let { JsonKeyStore.mapper.readValue<List<RepositoryData>>(it) }
                .orEmpty()
        }.distinctBy { it.url }

    /** Removes downloaded jars (and their converted `-jvm` copies) that no profile enables. */
    fun collectOrphans(): Int {
        // Fail safe: an empty profile list (e.g. unreadable profiles.json) must not look like "nothing is used".
        if (Profiles.manager.profiles.value.isEmpty()) return 0
        val used = enabledAcrossProfiles()
        var removed = 0
        extensionsDir.walkTopDown()
            .filter { it.isFile && it.extension == "jar" }
            .forEach { file ->
                val rel = relativeOf(file)
                val original = if (rel.endsWith("-jvm.jar")) rel.removeSuffix("-jvm.jar") + ".jar" else rel
                if (original !in used && file.delete()) removed++
            }
        return removed
    }

    // ---- one-time migration ---------------------------------------------------------

    /**
     * Before profiles existed, the repo list and installed jars were global. Move both into
     * the first profile so an existing install keeps working. Runs before profiles activate
     * so the first activation already sees the migrated state. Does nothing without a profile.
     */
    fun migrateToProfilesIfNeeded() {
        if (DesktopDataStore.getKey<Boolean>(MIGRATED_KEY) == true) return
        val firstId = ProfileRepository(File(PlatformPaths.dataDir, "profiles.json")).load().profiles.firstOrNull()?.id
            ?: return
        val store = storeOf(firstId)

        val legacyRepos = File(extensionsDir, "repos.json")
        if (legacyRepos.exists() && store.get(REPOS_KEY) == null) {
            store.put(REPOS_KEY, legacyRepos.readText())
            legacyRepos.renameTo(File(extensionsDir, "repos.json.migrated"))
        }
        if (store.get(ENABLED_KEY) == null) {
            val installed = if (extensionsDir.exists()) {
                extensionsDir.walkTopDown()
                    .filter { it.isFile && it.extension == "jar" && !it.name.endsWith("-jvm.jar") }
                    .map { relativeOf(it) }
                    .sorted()
                    .toList()
            } else emptyList()
            store.put(ENABLED_KEY, JsonKeyStore.mapper.writeValueAsString(installed))
        }
        store.save()
        DesktopDataStore.setKey(MIGRATED_KEY, true)
    }
}
