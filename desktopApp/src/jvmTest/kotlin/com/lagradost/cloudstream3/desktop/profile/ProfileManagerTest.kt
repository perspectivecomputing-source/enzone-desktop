package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileManagerTest {
    private val root: File = Files.createTempDirectory("enzone-profiles").toFile()
    private val secrets = InMemorySecretStore()
    private var store: JsonKeyStore? = null

    private fun newManager() = ProfileManager(
        repository = ProfileRepository(File(root, "profiles.json")),
        auth = ProfileAuthService(secrets, PinHasher(iterations = 1_000)),
        profilesRoot = File(root, "profiles"),
        onActiveStoreChanged = { store = it },
    )

    private fun ProfileManager.create(name: String, type: ProfileType = ProfileType.ADULT, pin: String? = null, parent: String? = null) =
        (createProfile(ProfileDraft(name, type = type), pin, parent) as ProfileOpResult.Done).profile!!

    @AfterTest
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun firstLaunchMigratesLegacyDataIntoMainAndSignsIn() {
        var cleared = false
        val manager = newManager()
        manager.initialize(mapOf("user_bookmarks" to "[1]")) { cleared = true }

        val main = manager.profiles.value.single()
        assertEquals("Main", main.name)
        assertEquals(main, manager.active.value)
        assertEquals("[1]", store!!.get("user_bookmarks"))
        assertTrue(cleared)
    }

    @Test
    fun multipleProfilesShowSelectorAfterRestart() {
        newManager().apply { initialize(); create("Second") }
        store = null
        val restarted = newManager().apply { initialize() }
        assertEquals(2, restarted.profiles.value.size, "profiles persist across restart")
        assertNull(restarted.active.value, "selector is shown when there is more than one profile")
        assertNull(store)
    }

    @Test
    fun pinProtectedProfileNeedsCorrectPin() {
        val manager = newManager().apply { initialize() }
        val private = manager.create("Private", pin = "4321")
        assertTrue(private.hasPin)

        assertIs<ProfileOpResult.AuthFailed>(manager.signIn(private.id, null))
        assertIs<ProfileOpResult.AuthFailed>(manager.signIn(private.id, "0000"))
        assertIs<ProfileOpResult.Done>(manager.signIn(private.id, "4321"))
        assertEquals(private.id, manager.active.value?.id)
    }

    @Test
    fun editingPinProtectedProfileNeedsItsPin() {
        val manager = newManager().apply { initialize() }
        val private = manager.create("Private", pin = "4321")
        val rename = ProfileDraft("Renamed")
        assertIs<ProfileOpResult.AuthFailed>(manager.updateProfile(private.id, rename, null))
        assertIs<ProfileOpResult.AuthFailed>(manager.deleteProfile(private.id, "1111"))
        assertIs<ProfileOpResult.Done>(manager.updateProfile(private.id, rename, "4321"))
        assertEquals("Renamed", manager.profiles.value.first { it.id == private.id }.name)
    }

    @Test
    fun kidsProfileRequiresParentPinToCreateLeaveAndEdit() {
        val manager = newManager().apply { initialize() }
        val kidsDraft = ProfileDraft("Kid", type = ProfileType.KIDS)
        assertIs<ProfileOpResult.Invalid>(manager.createProfile(kidsDraft, null, null), "no parent PIN yet")

        assertIs<ProfileOpResult.Done>(manager.setParentPin("9999", null))
        assertIs<ProfileOpResult.AuthFailed>(manager.createProfile(kidsDraft, null, "0000"))
        val kid = manager.create("Kid", ProfileType.KIDS, parent = "9999")

        manager.signIn(kid.id, null)
        assertEquals(AuthRequirement.PARENT_PIN, manager.requirementToSignOut())
        assertIs<ProfileOpResult.AuthFailed>(manager.signOut(null))
        assertEquals(kid.id, manager.active.value?.id)

        assertIs<ProfileOpResult.AuthFailed>(manager.createProfile(ProfileDraft("Sneaky"), null, null), "kids can't add adult profiles")
        assertIs<ProfileOpResult.AuthFailed>(manager.updateProfile(kid.id, kidsDraft.copy(name = "Kid2"), null))

        assertIs<ProfileOpResult.Done>(manager.signOut("9999"))
        assertNull(manager.active.value)
    }

    @Test
    fun switchingDirectlyOutOfKidsNeedsParentUnlock() {
        val manager = newManager().apply { initialize() }
        val main = manager.active.value!!
        manager.setParentPin("9999", null)
        val kid = manager.create("Kid", ProfileType.KIDS, parent = "9999")
        manager.signIn(kid.id, null)

        assertIs<ProfileOpResult.Invalid>(manager.signIn(main.id, null))
        assertEquals(kid.id, manager.active.value?.id)

        assertEquals(AuthResult.Success, manager.unlockParentalControls("9999"))
        assertIs<ProfileOpResult.Done>(manager.signIn(main.id, null))
        assertFalse(manager.parentUnlocked.value, "unlock ends with the kids session")
    }

    @Test
    fun changingParentPinNeedsCurrentPin() {
        val manager = newManager().apply { initialize() }
        manager.setParentPin("9999", null)
        assertIs<ProfileOpResult.AuthFailed>(manager.setParentPin("1111", null))
        assertIs<ProfileOpResult.Done>(manager.setParentPin("1111", "9999"))
        assertEquals(AuthResult.Success, manager.verify(AuthRequirement.PARENT_PIN, null, "1111"))
    }

    @Test
    fun profileDataIsIsolated() {
        val manager = newManager().apply { initialize() }
        val main = manager.active.value!!
        store!!.put("user_watch_history", "[\"main\"]")

        val other = manager.create("Other")
        manager.signOut(null)
        manager.signIn(other.id, null)
        assertNull(store!!.get("user_watch_history"), "other profile can't see Main's history")
        store!!.put("search_history", "[\"cartoons\"]")

        manager.signOut(null)
        manager.signIn(main.id, null)
        assertEquals("[\"main\"]", store!!.get("user_watch_history"))
        assertNull(store!!.get("search_history"))
    }

    @Test
    fun deleteRemovesDataAndKeepsOneAdult() {
        val manager = newManager().apply { initialize() }
        val main = manager.active.value!!
        assertIs<ProfileOpResult.Invalid>(manager.deleteProfile(main.id, null), "only profile")

        val other = manager.create("Other", pin = "5555")
        manager.signOut(null)
        manager.signIn(other.id, "5555")
        store!!.put("k", "\"v\"")
        assertTrue(manager.profileDir(other.id).exists())

        assertIs<ProfileOpResult.Done>(manager.deleteProfile(other.id, "5555"))
        assertNull(manager.active.value, "deleting the signed-in profile signs out")
        assertFalse(manager.profileDir(other.id).exists())
        assertNull(secrets.get("profile:${other.id}"))
        assertIs<ProfileOpResult.Invalid>(manager.deleteProfile(main.id, null), "last adult")
    }

    @Test
    fun noPinOrHashIsWrittenToProfileFiles() {
        val manager = newManager().apply { initialize() }
        manager.setParentPin("8642", null)
        manager.create("Private", pin = "1357")
        manager.create("Kid", ProfileType.KIDS, pin = "2468", parent = "8642")

        val written = root.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        // A 4-digit PIN can occur by chance inside random hash text, so match it as a whole JSON value.
        listOf("1357", "2468", "8642").forEach { secret ->
            assertFalse("\"$secret\"" in written, "PIN \"$secret\" leaked into app files")
        }
        assertFalse("pbkdf2" in written, "password hash leaked into app files")
        assertNotNull(secrets.get("parent"))
    }

    @Test
    fun touchIdSignsInWithoutCheckingThePin() {
        val manager = newManager().apply { initialize() }
        val private = manager.create("Private", pin = "4321")
        val gate = FakeTouchId(TouchIdOutcome.Success)

        val unlocked = manager.signInWithTouchId(private.id, gate)
        assertIs<TouchIdUnlock.SignedIn>(unlocked)
        assertEquals(private.id, manager.active.value?.id)
        assertEquals(1, gate.calls)
    }

    @Test
    fun declinedTouchIdDoesNotSignInOrBurnPinAttempts() {
        val manager = newManager().apply { initialize() }
        val private = manager.create("Private", pin = "4321")

        assertIs<TouchIdUnlock.ChoosePin>(manager.signInWithTouchId(private.id, FakeTouchId(TouchIdOutcome.UsePin)))
        repeat(6) {
            assertIs<TouchIdUnlock.Failed>(
                manager.signInWithTouchId(private.id, FakeTouchId(TouchIdOutcome.Failed("no match")))
            )
        }
        assertEquals("Main", manager.active.value?.name)
        assertIs<ProfileOpResult.Done>(manager.signIn(private.id, "4321"))
    }

    @Test
    fun touchIdCannotLeaveAKidsProfile() {
        val manager = newManager().apply { initialize() }
        manager.setParentPin("9999", null)
        val kid = manager.create("Kid", ProfileType.KIDS, parent = "9999")
        val main = manager.active.value!!
        manager.signIn(kid.id, null)
        val gate = FakeTouchId(TouchIdOutcome.Success)

        assertIs<TouchIdUnlock.Blocked>(manager.signInWithTouchId(main.id, gate))
        assertEquals(0, gate.calls, "Touch ID is not a parent PIN")
        assertEquals(kid.id, manager.active.value?.id)
    }

    @Test
    fun duplicateAndBlankNamesAreRejected() {
        val manager = newManager().apply { initialize() }
        assertIs<ProfileOpResult.Invalid>(manager.createProfile(ProfileDraft("  "), null, null))
        assertIs<ProfileOpResult.Invalid>(manager.createProfile(ProfileDraft("main"), null, null))
        assertIs<ProfileOpResult.Invalid>(manager.createProfile(ProfileDraft("Ok"), "12", null))
    }
}
