package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import java.io.File

/** App-wide wiring of [ProfileManager] to the real Keychain and data directory. */
object Profiles {
    val manager: ProfileManager by lazy {
        ProfileManager(
            repository = ProfileRepository(File(PlatformPaths.dataDir, "profiles.json")),
            auth = ProfileAuthService(SecretStore.platformDefault()),
            profilesRoot = File(PlatformPaths.dataDir, "profiles"),
            onActiveStoreChanged = DesktopDataStore::attachProfileStore,
        )
    }

    fun initialize() {
        manager.initialize(
            legacyData = DesktopDataStore.legacyProfileData(),
            clearLegacyData = DesktopDataStore::clearLegacyProfileData,
        )
    }
}
