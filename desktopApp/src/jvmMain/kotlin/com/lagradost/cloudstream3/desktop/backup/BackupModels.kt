package com.lagradost.cloudstream3.desktop.backup

import java.io.File

/**
 * Describes one backup. Written last into a backup folder, so a folder without a readable
 * manifest is an unfinished backup and is ignored.
 *
 * [files] maps each saved path (relative to the app data folder) to its SHA-256, which is how
 * a corrupted or edited backup is told apart from a good one.
 */
data class BackupManifest(
    val formatVersion: Int = BackupService.FORMAT_VERSION,
    val createdAt: Long,
    val appVersion: String,
    val files: Map<String, String>,
    val profileCount: Int = 0,
    val pinProtectedProfiles: Int = 0,
    val kidsProfiles: Int = 0,
)

data class BackupInfo(val dir: File, val manifest: BackupManifest) {
    val createdAt: Long get() = manifest.createdAt
}

/** When a backup last ran, kept apart from the backups so "no change" runs are still recorded. */
data class BackupStatus(
    /** Time of the newest backup that passes verification, or null if there is none. */
    val lastBackupAt: Long?,
    /** Time of the last run that finished without error, whether it saved anything or not. */
    val lastCheckedAt: Long?,
    val backupCount: Int,
)

sealed class BackupResult {
    data class Created(val info: BackupInfo) : BackupResult()

    /** Data is identical to the newest backup, so nothing new was written. */
    data class Unchanged(val newest: BackupInfo) : BackupResult()

    /** No profiles or library data exist yet. Backing that up would only push out a good backup. */
    object NothingToBackUp : BackupResult()

    object NotDue : BackupResult()
    data class Failed(val message: String) : BackupResult()
}

sealed class RestoreResult {
    data class Restored(val info: BackupInfo) : RestoreResult()

    /** Enzone data already exists here. Restore never overwrites it. */
    data class Refused(val reason: String) : RestoreResult()

    /** The backup was made by a newer Enzone than this one understands. */
    data class Unsupported(val reason: String) : RestoreResult()

    data class Corrupt(val reason: String) : RestoreResult()
    data class Failed(val message: String) : RestoreResult()
}
