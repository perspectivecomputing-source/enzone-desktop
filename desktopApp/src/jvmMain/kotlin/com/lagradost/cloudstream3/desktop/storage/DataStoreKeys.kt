package com.lagradost.cloudstream3.desktop.storage

/**
 * Names of the data store keys shared by every profile.
 *
 * Kept apart from [DesktopDataStore] on purpose: reading this set must not load the global
 * store file. Backup and restore need the names before they decide whether the file may be read.
 */
object DataStoreKeys {
    const val AUTO_UPDATE_PLUGINS = "auto_update_plugins"
    const val EXTENSIONS_SCOPED = "extensions_scoped_v1"
    const val AUTO_BACKUP = "auto_backup_enabled"

    val GLOBAL: Set<String> = setOf(AUTO_UPDATE_PLUGINS, EXTENSIONS_SCOPED, AUTO_BACKUP)
}
