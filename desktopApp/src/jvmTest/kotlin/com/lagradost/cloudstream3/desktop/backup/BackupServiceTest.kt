package com.lagradost.cloudstream3.desktop.backup

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupServiceTest {
    private val base: File = Files.createTempDirectory("enzone-backup-test").toFile()
    private val appData = File(base, "app").apply { mkdirs() }
    private val backups = File(base, "home/enzone/backup")
    private var now = 1_800_000_000_000L
    private val hour = 60L * 60 * 1000

    private val adultId = "11111111-aaaa-bbbb-cccc-000000000001"
    private val kidsId = "22222222-aaaa-bbbb-cccc-000000000002"

    private fun service(
        keep: Int = BackupService.DEFAULT_KEEP,
        supportedProfilesVersion: Int = Int.MAX_VALUE,
    ) = BackupService(
        appDataDir = appData,
        backupRoot = backups,
        appVersion = "9.9.9",
        globalKeys = setOf("auto_update_plugins", "auto_backup_enabled"),
        supportedProfilesVersion = supportedProfilesVersion,
        clock = { now },
        keep = keep,
    )

    private fun write(rel: String, text: String) =
        File(appData, rel).apply { parentFile.mkdirs() }.writeText(text)

    private fun seedUserData(planToWatch: String = "Alien") {
        write(
            "data/profiles.json",
            """{"version":2,"profiles":[
              {"id":"$adultId","name":"Main","type":"ADULT","hasPin":true},
              {"id":"$kidsId","name":"Kid","type":"KIDS","hasPin":false}]}""",
        )
        write("data/datastore.json", """{"auto_update_plugins":"true"}""")
        write("data/profiles/$adultId/datastore.json", """{"user_bookmarks":"[{\"name\":\"$planToWatch\",\"status\":\"PLANTOWATCH\"}]"}""")
        write("data/profiles/$kidsId/datastore.json", """{"user_watch_history":"[]"}""")
    }

    @AfterTest
    fun cleanup() {
        base.deleteRecursively()
    }

    // ---- what goes in --------------------------------------------------------------

    @Test
    fun backupContainsProfileAndLibraryDataAndNothingElse() {
        seedUserData()
        // Things that must never be copied: PIN verifiers, plugins, logs, downloads.
        write("data/profile-secrets.json", """{"profile:$adultId":"pbkdf2-hash"}""")
        write("Extensions/Repo/plugin.jar", "jar")
        write("logs/enzone-debug.log", "log")
        write("Downloads/movie.mp4", "video")
        write("data/profiles/avatars/old.jpg", "img")

        val result = service().backupNow()
        val info = assertIs<BackupResult.Created>(result).info

        assertEquals(
            setOf(
                "data/profiles.json",
                "data/datastore.json",
                "data/profiles/$adultId/datastore.json",
                "data/profiles/$kidsId/datastore.json",
            ),
            info.manifest.files.keys,
        )
        info.manifest.files.keys.forEach { assertTrue(File(info.dir, it).isFile, "$it is saved") }
        assertFalse(info.dir.walkTopDown().any { it.name == "profile-secrets.json" }, "PIN verifiers are not backed up")
        assertFalse(info.dir.walkTopDown().any { it.extension == "jar" || it.extension == "log" || it.extension == "mp4" })
        assertEquals(2, info.manifest.profileCount)
        assertEquals(1, info.manifest.pinProtectedProfiles)
        assertEquals(1, info.manifest.kidsProfiles)
        assertEquals("9.9.9", info.manifest.appVersion)
        assertNull(service().verify(info))
    }

    @Test
    fun anEmptyInstallIsNeverBackedUp() {
        write("data/datastore.json", """{"auto_update_plugins":"true"}""")

        assertEquals(BackupResult.NothingToBackUp, service().backupNow())
        assertFalse(backups.exists() && backups.listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun anEmptyInstallDoesNotPushOutAGoodBackup() {
        seedUserData()
        val svc = service()
        assertIs<BackupResult.Created>(svc.backupNow())

        // A wiped install: nothing to save, and the existing backup stays the newest valid one.
        File(appData, "data").deleteRecursively()
        now += 13 * hour
        assertEquals(BackupResult.NothingToBackUp, svc.runIfDue())
        assertEquals(1, svc.listBackups().size)
        assertNotNull(svc.latestValid())
    }

    // ---- schedule ------------------------------------------------------------------

    @Test
    fun backsUpOnlyWhenTheLastOneIsTwelveHoursOld() {
        seedUserData()
        val svc = service()

        assertIs<BackupResult.Created>(svc.runIfDue(), "first run: no backup yet")

        now += 11 * hour + 59 * 60_000
        seedUserData(planToWatch = "Heat")
        assertEquals(BackupResult.NotDue, svc.runIfDue(), "11h59m: not due")

        now += 60_000
        assertIs<BackupResult.Created>(svc.runIfDue(), "12h: due, data changed")
        assertEquals(2, svc.listBackups().size)
    }

    @Test
    fun unchangedDataIsCheckedButNotSavedAgain() {
        seedUserData()
        val svc = service()
        assertIs<BackupResult.Created>(svc.runIfDue())

        now += 12 * hour
        assertIs<BackupResult.Unchanged>(svc.runIfDue())
        assertEquals(1, svc.listBackups().size, "no duplicate backup")

        // The check counts as a run, so it isn't repeated every hour.
        now += hour
        assertEquals(BackupResult.NotDue, svc.runIfDue())
        assertEquals(now - hour, svc.status().lastCheckedAt)
    }

    @Test
    fun aClockSetBackDoesNotBlockBackupsUntilItCatchesUp() {
        seedUserData()
        val svc = service()
        assertIs<BackupResult.Created>(svc.runIfDue())

        now -= 48 * hour
        seedUserData(planToWatch = "Heat")
        assertIs<BackupResult.Created>(svc.runIfDue())
    }

    @Test
    fun keepsOnlyTheNewestBackups() {
        val svc = service(keep = 3)
        repeat(5) { i ->
            seedUserData(planToWatch = "Movie $i")
            assertIs<BackupResult.Created>(svc.backupNow())
            now += 13 * hour
        }

        val kept = svc.listBackups()
        assertEquals(3, kept.size)
        assertTrue(kept.first().createdAt > kept.last().createdAt)
        val newest = File(kept.first().dir, "data/profiles/$adultId/datastore.json").readText()
        assertTrue("Movie 4" in newest, "the newest backup is the one kept")
    }

    // ---- integrity -----------------------------------------------------------------

    @Test
    fun aCorruptedNewestBackupFallsBackToThePreviousOne() {
        seedUserData(planToWatch = "Old")
        val svc = service()
        val older = assertIs<BackupResult.Created>(svc.backupNow()).info
        now += 13 * hour
        seedUserData(planToWatch = "New")
        val newer = assertIs<BackupResult.Created>(svc.backupNow()).info

        File(newer.dir, "data/profiles/$adultId/datastore.json").writeText("""{"tampered":"yes"}""")

        assertNotNull(svc.verify(newer))
        assertEquals(older.dir, svc.latestValid()?.dir)
        File(appData, "data").deleteRecursively()
        assertEquals(older.dir, svc.restoreOffer()?.dir, "a fresh install is offered the good one")
    }

    @Test
    fun aMissingFileMakesABackupInvalid() {
        seedUserData()
        val info = assertIs<BackupResult.Created>(service().backupNow()).info
        File(info.dir, "data/profiles.json").delete()

        assertTrue(service().verify(info)!!.contains("missing"))
        assertNull(service().latestValid())
    }

    @Test
    fun aManifestNamingAPathOutsideTheDataFilesIsRejected() {
        seedUserData()
        val svc = service()
        val info = assertIs<BackupResult.Created>(svc.backupNow()).info
        val evil = info.copy(
            manifest = info.manifest.copy(files = info.manifest.files + ("data/../../escape.txt" to "00")),
        )

        assertTrue(svc.verify(evil)!!.contains("unexpected file"))
        File(appData, "data").deleteRecursively()
        assertIs<RestoreResult.Corrupt>(svc.restore(evil))
        assertFalse(File(base, "escape.txt").exists())
    }

    @Test
    fun anUnfinishedBackupFolderIsIgnoredAndCleanedUp() {
        seedUserData()
        val svc = service()
        File(backups, ".tmp-20260101T000000Z/data").mkdirs()
        File(backups, "20260102T000000Z").mkdirs() // finished folder name, but no manifest

        assertTrue(svc.listBackups().isEmpty())
        assertNull(svc.latestValid())

        assertIs<BackupResult.Created>(svc.backupNow())
        assertFalse(File(backups, ".tmp-20260101T000000Z").exists(), "temp folder removed")
        assertEquals(1, svc.listBackups().size)
        assertFalse(File(backups, "20260102T000000Z").exists(), "manifest-less folder pruned")
    }

    // ---- restoring -----------------------------------------------------------------

    @Test
    fun restoreOnAFreshInstallBringsEverythingBack() {
        seedUserData(planToWatch = "Alien")
        val svc = service()
        val info = assertIs<BackupResult.Created>(svc.backupNow()).info
        val originals = info.manifest.files.keys.associateWith { File(appData, it).readBytes() }

        File(appData, "data").deleteRecursively() // the app is gone, the data with it
        assertFalse(svc.hasUserData())
        val offer = assertNotNull(svc.restoreOffer())

        assertIs<RestoreResult.Restored>(svc.restore(offer))

        originals.forEach { (rel, bytes) -> assertContentEquals(bytes, File(appData, rel).readBytes(), rel) }
        assertTrue(svc.hasUserData())
        assertNull(svc.restoreOffer(), "no second offer once data exists")
        assertFalse(File(appData, "data").walkTopDown().any { it.name.endsWith(".restore") }, "no temp files left behind")
    }

    @Test
    fun restoreNeverOverwritesExistingData() {
        seedUserData(planToWatch = "Alien")
        val svc = service()
        val info = assertIs<BackupResult.Created>(svc.backupNow()).info
        seedUserData(planToWatch = "Changed since")

        assertIs<RestoreResult.Refused>(svc.restore(info))
        assertTrue("Changed since" in File(appData, "data/profiles/$adultId/datastore.json").readText())
        assertNull(svc.restoreOffer())
    }

    @Test
    fun unreadableProfilesAreTreatedAsDataAndNeverRestoredOver() {
        write("data/profiles.json", "{ this is not json")
        assertTrue(service().hasUserData())

        write("data/profiles.json", "")
        File(appData, "data/profiles.json").delete()
        write("data/profiles/$adultId/datastore.json", """{"user_bookmarks":"[1,2,3]"}""")
        assertTrue(service().hasUserData(), "a profile library without a profile list is still data")
    }

    @Test
    fun aBackupFromANewerEnzoneIsRefused() {
        seedUserData()
        val svc = service()
        val info = assertIs<BackupResult.Created>(svc.backupNow()).info
        val newer = info.copy(manifest = info.manifest.copy(formatVersion = BackupService.FORMAT_VERSION + 1))
        File(appData, "data").deleteRecursively()

        assertIs<RestoreResult.Unsupported>(svc.restore(newer))
        assertFalse(svc.hasUserData(), "nothing was written")
    }

    @Test
    fun aBackupWithANewerProfileFormatIsRefused() {
        seedUserData()
        write("data/profiles.json", """{"version":99,"profiles":[{"id":"$adultId","name":"Main"}]}""")
        val info = assertIs<BackupResult.Created>(service().backupNow()).info
        File(appData, "data").deleteRecursively()

        assertIs<RestoreResult.Unsupported>(service(supportedProfilesVersion = 2).restore(info))
        assertFalse(File(appData, "data/profiles.json").exists())
    }

    // ---- privacy -------------------------------------------------------------------

    @Test
    fun backupFoldersAndFilesAreOwnerOnly() {
        seedUserData()
        val info = assertIs<BackupResult.Created>(service().backupNow()).info

        fun perms(f: File) = Files.getPosixFilePermissions(f.toPath())
        val othersAndGroup = setOf(
            PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_WRITE, PosixFilePermission.GROUP_EXECUTE,
            PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_WRITE, PosixFilePermission.OTHERS_EXECUTE,
        )
        assertTrue(perms(backups).none { it in othersAndGroup }, "backup root")
        assertTrue(perms(backups.parentFile).none { it in othersAndGroup }, "~/enzone")
        info.dir.walkTopDown().forEach { assertTrue(perms(it).none { p -> p in othersAndGroup }, it.path) }
    }
}
