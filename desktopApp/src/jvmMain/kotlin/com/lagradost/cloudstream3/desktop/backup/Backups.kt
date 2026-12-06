package com.lagradost.cloudstream3.desktop.backup

import com.lagradost.cloudstream3.desktop.AppInfo
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.profile.ProfilesDocument
import com.lagradost.cloudstream3.desktop.storage.DataStoreKeys
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * App-wide wiring of [BackupService]: where backups live, the hourly "is a backup due?" check,
 * and what the Settings screen shows.
 *
 * The service only saves when the newest backup is 12 hours old, so the hourly check is cheap
 * and is what catches an app left open for days.
 */
object Backups {
    val service: BackupService by lazy {
        BackupService(
            appDataDir = PlatformPaths.appDataDir,
            backupRoot = PlatformPaths.backupDir,
            appVersion = AppInfo.VERSION,
            globalKeys = DataStoreKeys.GLOBAL,
            supportedProfilesVersion = ProfilesDocument.CURRENT_VERSION,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null

    private val _status = MutableStateFlow<BackupStatus?>(null)
    val status: StateFlow<BackupStatus?> = _status.asStateFlow()

    /** Result text of the last run that did something worth telling the user, e.g. a failure. */
    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    val folder get() = PlatformPaths.backupDir

    /**
     * Offered on launch: the newest good backup, only when this install has no data of its own.
     * Never throws; a problem reading the backup folder just means no offer.
     */
    fun restoreOffer(): BackupInfo? = try {
        service.restoreOffer()
    } catch (e: Exception) {
        DesktopDebugLog.warn("backup", "could not check for a backup to restore: ${e.message}")
        null
    }

    /**
     * Starts the check-every-hour loop. Call once, after profiles are initialized: before that
     * the data folder may still be half-migrated and shouldn't be what a backup captures.
     */
    @Synchronized
    fun start() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (isActive) {
                if (DesktopSettings.autoBackup()) runOnce(ignoreSchedule = false)
                else refreshStatus()
                delay(CHECK_INTERVAL_MS)
            }
        }
    }

    /** The "Back up now" button: ignores the 12-hour wait, but still saves nothing if data is unchanged. */
    suspend fun backUpNow(): BackupResult = withContext(Dispatchers.IO) { runOnce(ignoreSchedule = true) }

    private fun runOnce(ignoreSchedule: Boolean): BackupResult {
        val result = if (ignoreSchedule) service.backupNow() else service.runIfDue()
        when (result) {
            is BackupResult.Created -> {
                _problem.value = null
                DesktopDebugLog.info("backup", "saved ${result.info.dir.name} (${result.info.manifest.files.size} files)")
            }
            is BackupResult.Unchanged -> _problem.value = null
            is BackupResult.Failed -> {
                _problem.value = result.message
                DesktopDebugLog.error("backup", "backup failed: ${result.message}")
            }
            BackupResult.NotDue, BackupResult.NothingToBackUp -> Unit
        }
        refreshStatus()
        return result
    }

    fun refreshStatus() {
        _status.value = runCatching { service.status() }.getOrNull()
    }

    /** Loads what a restore wrote into the already-running app. */
    fun applyRestoredGlobalData() = DesktopDataStore.reloadGlobalFromDisk()

    private const val CHECK_INTERVAL_MS = 60L * 60 * 1000
}
