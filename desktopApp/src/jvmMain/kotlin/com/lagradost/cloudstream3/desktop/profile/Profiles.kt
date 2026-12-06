package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.desktop.loader.PluginActivation
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.desktop.repo.ProfileExtensions
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import java.io.File

/** App-wide wiring of [ProfileManager] to the real Keychain and data directory. */
object Profiles {
    val manager: ProfileManager by lazy {
        ProfileManager(
            repository = ProfileRepository(File(PlatformPaths.dataDir, "profiles.json")),
            auth = ProfileAuthService(SecretStore.platformDefault()),
            profilesRoot = File(PlatformPaths.dataDir, "profiles"),
            onActiveStoreChanged = { store ->
                // Order matters: the data store must point at the new profile before anything reads it.
                DesktopDataStore.attachProfileStore(store)
                DesktopRepositoryManager.reloadForActiveProfile()
                PluginActivation.apply()
            },
        )
    }

    fun initialize() {
        // Must run before activation, so the first activation already sees migrated repos and jars.
        ProfileExtensions.migrateToProfilesIfNeeded()
        manager.initialize(
            legacyData = DesktopDataStore.legacyProfileData(),
            clearLegacyData = DesktopDataStore::clearLegacyProfileData,
        )
        ProfileExtensions.collectOrphans()
    }
}
