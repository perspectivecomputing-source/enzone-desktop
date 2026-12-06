package com.lagradost.cloudstream3.desktop.backup

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Backs up and restores Enzone's user data: the profile list, every profile's library
 * (bookmarks, Plan to Watch, watch history, settings, repository and plugin lists), and the
 * global settings.
 *
 * Deliberately not saved:
 *  - PINs. They live in the macOS Keychain and four digits can't be protected in a plain file.
 *  - Plugin files. They are listed in each profile's data and downloaded again on restore.
 *  - Logs, caches and downloaded media.
 *
 * Backups live in `<backupRoot>/<UTC timestamp>/`. Each one is built in a hidden temporary
 * folder and renamed into place, so the folder either exists complete or not at all.
 */
class BackupService(
    private val appDataDir: File,
    val backupRoot: File,
    private val appVersion: String,
    /** Names of settings shared by every profile; data under any other name is user data. */
    private val globalKeys: Set<String> = emptySet(),
    /** Newest profiles.json version this build can read. A newer backup is refused. */
    private val supportedProfilesVersion: Int = Int.MAX_VALUE,
    private val clock: () -> Long = System::currentTimeMillis,
    private val keep: Int = DEFAULT_KEEP,
    private val dueAfterMs: Long = DEFAULT_DUE_AFTER_MS,
) {
    // ---- what exists ---------------------------------------------------------------

    /**
     * True when this install holds anything a user created. This decides whether a restore
     * is offered, so it errs towards true: unreadable files count as data, and a restore is
     * never offered on top of them.
     */
    fun hasUserData(): Boolean {
        val profiles = File(appDataDir, PROFILES_FILE)
        if (profiles.isFile) {
            val readable = runCatching { mapper.readTree(profiles).path("profiles").size() }
            if (readable.isFailure || readable.getOrThrow() > 0) return true
        }
        val global = File(appDataDir, GLOBAL_STORE_FILE)
        if (global.isFile) {
            val readable = runCatching { mapper.readTree(global).fieldNames().asSequence().toSet() }
            if (readable.isFailure || readable.getOrThrow().any { it !in globalKeys }) return true
        }
        return profileStores().any { it.length() > EMPTY_STORE_BYTES }
    }

    /** Backed-up files, as paths relative to [appDataDir], in a stable order. */
    private fun dataFiles(): List<String> = buildList {
        for (rel in listOf(PROFILES_FILE, GLOBAL_STORE_FILE)) {
            if (File(appDataDir, rel).isFile) add(rel)
        }
        profileStores().forEach { add(it.relativeTo(appDataDir).invariantSeparatorsPath) }
    }

    private fun profileStores(): List<File> =
        File(appDataDir, PROFILES_DIR).listFiles { f -> f.isDirectory }
            ?.sortedBy { it.name }
            ?.map { File(it, "datastore.json") }
            ?.filter { it.isFile }
            .orEmpty()

    // ---- backing up ----------------------------------------------------------------

    /** Backs up when the last successful run is at least [dueAfterMs] old. */
    fun runIfDue(): BackupResult = if (isDue()) backupNow() else BackupResult.NotDue

    fun isDue(): Boolean {
        val now = clock()
        val last = listOfNotNull(latestValid()?.createdAt, readStatus()?.lastRunAt).maxOrNull() ?: return true
        // A last run "in the future" means the clock was set back; don't wait for it to catch up.
        return last > now + CLOCK_SKEW_MS || now - last >= dueAfterMs
    }

    /** Never throws: callers run this from a timer and a button. */
    @Synchronized
    fun backupNow(force: Boolean = false): BackupResult =
        try {
            createBackup(force)
        } catch (e: Exception) {
            BackupResult.Failed(e.message ?: e.javaClass.simpleName)
        }

    private fun createBackup(force: Boolean): BackupResult {
        if (!hasUserData()) return BackupResult.NothingToBackUp

        secureDir(backupRoot.parentFile)
        secureDir(backupRoot)
        removeUnfinished()

        // Read each file once and use those bytes for the hash and the copy, so what is
        // checksummed is exactly what is saved even if the app writes in the meantime.
        val snapshot = dataFiles().associateWith { File(appDataDir, it).readBytes() }
        val hashes = snapshot.mapValues { sha256(it.value) }

        val newest = latestValid()
        if (!force && newest != null && newest.manifest.files == hashes) {
            writeStatus(clock(), "unchanged")
            return BackupResult.Unchanged(newest)
        }

        val createdAt = clock()
        val name = uniqueName(createdAt)
        val staging = File(backupRoot, "$TEMP_PREFIX$name")
        staging.deleteRecursively()
        try {
            // Owner-only before anything is written, so the files are never readable in between.
            staging.mkdirs()
            setPermissions(staging.toPath(), "rwx------")
            for ((rel, bytes) in snapshot) {
                val target = File(staging, rel)
                target.parentFile.mkdirs()
                target.writeBytes(bytes)
            }
            val manifest = BackupManifest(
                createdAt = createdAt,
                appVersion = appVersion,
                files = hashes,
                profileCount = countProfiles(snapshot[PROFILES_FILE]) { true },
                pinProtectedProfiles = countProfiles(snapshot[PROFILES_FILE]) { it.path("hasPin").asBoolean(false) },
                kidsProfiles = countProfiles(snapshot[PROFILES_FILE]) { it.path("type").asText() == "KIDS" },
            )
            File(staging, MANIFEST_FILE).writeBytes(mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest))
            restrictToOwner(staging)
            Files.move(staging.toPath(), File(backupRoot, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        }

        writeStatus(createdAt, "created")
        prune()
        val info = BackupInfo(File(backupRoot, name), readManifest(File(backupRoot, name))!!)
        return BackupResult.Created(info)
    }

    private fun countProfiles(profilesJson: ByteArray?, predicate: (com.fasterxml.jackson.databind.JsonNode) -> Boolean): Int {
        if (profilesJson == null) return 0
        return runCatching {
            mapper.readTree(profilesJson).path("profiles").count(predicate)
        }.getOrDefault(0)
    }

    // ---- reading backups -----------------------------------------------------------

    /** Every backup folder with a readable manifest, newest first. Integrity is not checked here. */
    fun listBackups(): List<BackupInfo> =
        backupDirs().mapNotNull { dir -> readManifest(dir)?.let { BackupInfo(dir, it) } }
            .sortedWith(compareByDescending<BackupInfo> { it.createdAt }.thenByDescending { it.dir.name })

    fun latestValid(): BackupInfo? = listBackups().firstOrNull { verify(it) == null }

    fun status(): BackupStatus = BackupStatus(
        lastBackupAt = latestValid()?.createdAt,
        lastCheckedAt = readStatus()?.lastRunAt,
        backupCount = listBackups().size,
    )

    /** Null when the backup is complete and untouched, otherwise what is wrong with it. */
    fun verify(info: BackupInfo): String? {
        val manifest = info.manifest
        if (manifest.files.isEmpty()) return "the backup is empty"
        for ((rel, expected) in manifest.files) {
            if (!ALLOWED_PATH.matches(rel)) return "unexpected file $rel"
            val file = File(info.dir, rel)
            if (!file.isFile) return "missing $rel"
            if (sha256(file.readBytes()) != expected) return "$rel does not match its checksum"
        }
        return null
    }

    // ---- restoring -----------------------------------------------------------------

    /** The backup to offer on launch: only when this install has no data of its own. */
    fun restoreOffer(): BackupInfo? = if (hasUserData()) null else latestValid()

    /**
     * Copies [info] into the app data folder. Refuses when data already exists unless [force],
     * checks every checksum first, and only ever writes the known data file names.
     */
    @Synchronized
    fun restore(info: BackupInfo, force: Boolean = false): RestoreResult {
        if (!force && hasUserData()) return RestoreResult.Refused("Enzone data already exists on this Mac.")
        if (info.manifest.formatVersion > FORMAT_VERSION) {
            return RestoreResult.Unsupported("This backup was made by a newer version of Enzone. Update the app and try again.")
        }
        verify(info)?.let { return RestoreResult.Corrupt(it) }

        val profilesVersion = runCatching {
            mapper.readTree(File(info.dir, PROFILES_FILE)).path("version").asInt(1)
        }.getOrDefault(1)
        if (profilesVersion > supportedProfilesVersion) {
            return RestoreResult.Unsupported("This backup uses a newer profile format than this version of Enzone supports.")
        }

        return try {
            // Profile libraries first and profiles.json last: if this stops part way, profiles.json
            // is still missing, so the next launch offers the restore again instead of half a profile list.
            val ordered = info.manifest.files.keys.sortedBy {
                when (it) {
                    PROFILES_FILE -> 2
                    GLOBAL_STORE_FILE -> 1
                    else -> 0
                }
            }
            for (rel in ordered) {
                val target = File(appDataDir, rel)
                target.parentFile.mkdirs()
                val temp = File(target.parentFile, "${target.name}.restore")
                File(info.dir, rel).copyTo(temp, overwrite = true)
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
            RestoreResult.Restored(info)
        } catch (e: Exception) {
            RestoreResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    // ---- housekeeping --------------------------------------------------------------

    private fun backupDirs(): List<File> =
        backupRoot.listFiles { f -> f.isDirectory && FOLDER_NAME.matches(f.name) }
            ?.sortedByDescending { it.name }
            .orEmpty()

    private fun readManifest(dir: File): BackupManifest? =
        runCatching { mapper.readValue<BackupManifest>(File(dir, MANIFEST_FILE)) }.getOrNull()

    /** Keeps the newest [keep] good backups. Damaged folders go once a good one exists. */
    private fun prune() {
        var keptValid = 0
        for (dir in backupDirs()) {
            val info = readManifest(dir)?.let { BackupInfo(dir, it) }
            val valid = info != null && verify(info) == null
            when {
                valid && keptValid < keep -> keptValid++
                valid -> dir.deleteRecursively()
                keptValid > 0 -> dir.deleteRecursively()
            }
        }
    }

    private fun removeUnfinished() {
        backupRoot.listFiles { f -> f.isDirectory && f.name.startsWith(TEMP_PREFIX) }
            ?.forEach { it.deleteRecursively() }
    }

    private fun uniqueName(createdAt: Long): String {
        val base = FOLDER_TIME.format(java.time.Instant.ofEpochMilli(createdAt))
        var name = base
        var n = 2
        while (File(backupRoot, name).exists()) name = "$base-${n++}"
        return name
    }

    internal data class RunStatus(val lastRunAt: Long = 0, val result: String = "")

    private fun readStatus(): RunStatus? =
        runCatching { mapper.readValue<RunStatus>(File(backupRoot, STATUS_FILE)) }.getOrNull()

    private fun writeStatus(at: Long, result: String) {
        val file = File(backupRoot, STATUS_FILE)
        val temp = File(backupRoot, "$STATUS_FILE.tmp")
        temp.writeBytes(mapper.writeValueAsBytes(RunStatus(at, result)))
        restrictToOwner(temp)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    // Backups hold watch history and the like. The home folder is readable by other local
    // users on macOS by default, so the backup folders and files are owner-only.
    private fun secureDir(dir: File?) {
        if (dir == null) return
        dir.mkdirs()
        setPermissions(dir.toPath(), "rwx------")
    }

    private fun restrictToOwner(root: File) {
        root.walkTopDown().forEach {
            setPermissions(it.toPath(), if (it.isDirectory) "rwx------" else "rw-------")
        }
    }

    private fun setPermissions(path: Path, perms: String) {
        runCatching { Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(perms)) }
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val DEFAULT_KEEP = 14
        const val DEFAULT_DUE_AFTER_MS = 12L * 60 * 60 * 1000

        const val PROFILES_FILE = "data/profiles.json"
        const val GLOBAL_STORE_FILE = "data/datastore.json"
        private const val PROFILES_DIR = "data/profiles"
        private const val MANIFEST_FILE = "manifest.json"
        private const val STATUS_FILE = "status.json"
        private const val TEMP_PREFIX = ".tmp-"
        private const val EMPTY_STORE_BYTES = 2L // "{}"
        private const val CLOCK_SKEW_MS = 5L * 60 * 1000

        // The only paths a backup may contain. A manifest naming anything else is rejected,
        // which also rules out "..": a restore can't be steered outside the app data folder.
        private val ALLOWED_PATH = Regex("""^data/(profiles\.json|datastore\.json|profiles/[A-Za-z0-9_-]{1,64}/datastore\.json)$""")
        private val FOLDER_NAME = Regex("""^\d{8}T\d{6}Z(-\d+)?$""")
        private val FOLDER_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

        private val mapper get() = JsonKeyStore.mapper

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
