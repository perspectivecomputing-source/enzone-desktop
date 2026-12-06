package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.desktop.storage.JsonKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

/** Which secret an operation needs before [ProfileManager] will perform it. */
enum class AuthRequirement { NONE, PROFILE_PIN, PARENT_PIN }

sealed class ProfileOpResult {
    data class Done(val profile: UserProfile? = null) : ProfileOpResult()
    data class AuthFailed(val result: AuthResult) : ProfileOpResult()
    data class Invalid(val message: String) : ProfileOpResult()
}

data class ProfileDraft(
    val name: String,
    val avatar: ProfileAvatar = ProfileAvatar(),
    val type: ProfileType = ProfileType.ADULT,
    val restrictions: ContentRestrictions = ContentRestrictions(),
)

/**
 * Single source of truth for profiles and the signed-in profile. Every mutation checks
 * its own authorization, so UI bugs can't skip a PIN.
 */
class ProfileManager(
    private val repository: ProfileRepository,
    private val auth: ProfileAuthService,
    private val profilesRoot: File,
    private val onActiveStoreChanged: (JsonKeyStore?) -> Unit,
) {
    private val _profiles = MutableStateFlow<List<UserProfile>>(emptyList())
    val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()

    private val _active = MutableStateFlow<UserProfile?>(null)
    val active: StateFlow<UserProfile?> = _active.asStateFlow()

    private val _parentUnlocked = MutableStateFlow(false)
    /** True after the parent PIN was entered during the current kids session. */
    val parentUnlocked: StateFlow<Boolean> = _parentUnlocked.asStateFlow()

    private var lastActiveId: String? = null

    /**
     * Loads profiles, migrating single-user data into a "Main" profile on first run, and
     * signs straight in when there is exactly one profile without a PIN.
     */
    @Synchronized
    fun initialize(legacyData: Map<String, String> = emptyMap(), clearLegacyData: () -> Unit = {}) {
        val doc = repository.load()
        lastActiveId = doc.lastActiveId
        _profiles.value = doc.profiles
        if (doc.profiles.isEmpty()) {
            val main = UserProfile(id = newId(), name = "Main")
            if (legacyData.isNotEmpty()) {
                val store = storeFor(main.id)
                store.replaceAll(legacyData)
            }
            _profiles.value = listOf(main)
            persist()
            if (legacyData.isNotEmpty()) clearLegacyData()
        }
        val only = _profiles.value.singleOrNull()
        if (only != null && !only.hasPin) activate(only)
    }

    fun hasParentPin(): Boolean = auth.hasParentPin()

    fun requirementToSignIn(profile: UserProfile): AuthRequirement =
        if (profile.hasPin) AuthRequirement.PROFILE_PIN else AuthRequirement.NONE

    fun requirementToManage(profile: UserProfile): AuthRequirement = when {
        profile.isKids -> AuthRequirement.PARENT_PIN
        profile.hasPin -> AuthRequirement.PROFILE_PIN
        else -> AuthRequirement.NONE
    }

    fun requirementToSignOut(): AuthRequirement =
        if (_active.value?.isKids == true) AuthRequirement.PARENT_PIN else AuthRequirement.NONE

    /** Kids profiles can't create or edit profiles without the parent PIN. */
    fun requirementToCreate(type: ProfileType): AuthRequirement =
        if (type == ProfileType.KIDS || _active.value?.isKids == true) AuthRequirement.PARENT_PIN
        else AuthRequirement.NONE

    /** Checks a credential without changing anything, e.g. before opening an editor. */
    fun verify(requirement: AuthRequirement, profileId: String?, pin: String): AuthResult = when (requirement) {
        AuthRequirement.NONE -> AuthResult.Success
        AuthRequirement.PROFILE_PIN -> auth.verifyProfilePin(requireNotNull(profileId), pin)
        AuthRequirement.PARENT_PIN -> auth.verifyParentPin(pin)
    }

    fun signIn(profileId: String, pin: String?): ProfileOpResult {
        val profile = find(profileId) ?: return ProfileOpResult.Invalid("Profile not found")
        if (blockedByKidsSession(profileId)) {
            return ProfileOpResult.Invalid("Enter the parent PIN to leave a kids profile")
        }
        check(profile, requirementToSignIn(profile), pin)?.let { return it }
        activate(profile)
        return ProfileOpResult.Done(profile)
    }

    /**
     * Opens a PIN-protected profile after Touch ID succeeds. The PIN is not
     * revealed or checked. A declined or missing fingerprint does not sign in
     * and does not count toward the PIN lockout.
     */
    fun signInWithTouchId(profileId: String, touchId: TouchIdGate): TouchIdUnlock {
        val profile = find(profileId) ?: return TouchIdUnlock.Blocked("Profile not found")
        if (blockedByKidsSession(profileId)) {
            return TouchIdUnlock.Blocked("Enter the parent PIN to leave a kids profile")
        }
        if (!profile.hasPin) {
            activate(profile)
            return TouchIdUnlock.SignedIn(profile)
        }
        return when (val outcome = touchId.authenticate("Unlock ${profile.name}")) {
            TouchIdOutcome.Success -> {
                activate(profile)
                TouchIdUnlock.SignedIn(profile)
            }
            TouchIdOutcome.UsePin -> TouchIdUnlock.ChoosePin
            TouchIdOutcome.Cancelled -> TouchIdUnlock.Cancelled
            TouchIdOutcome.Unavailable -> TouchIdUnlock.Unavailable
            is TouchIdOutcome.Failed -> TouchIdUnlock.Failed(outcome.message)
        }
    }

    fun signOut(parentPin: String?): ProfileOpResult {
        check(_active.value, requirementToSignOut(), parentPin)?.let { return it }
        activate(null)
        return ProfileOpResult.Done()
    }

    fun unlockParentalControls(parentPin: String): AuthResult {
        val result = auth.verifyParentPin(parentPin)
        if (result == AuthResult.Success) _parentUnlocked.value = true
        return result
    }

    fun lockParentalControls() {
        _parentUnlocked.value = false
    }

    fun setParentPin(newPin: String, currentPin: String?): ProfileOpResult {
        if (!PinHasher.isValidFormat(newPin)) return invalidPin()
        if (auth.hasParentPin()) check(null, AuthRequirement.PARENT_PIN, currentPin)?.let { return it }
        auth.setParentPin(newPin)
        return ProfileOpResult.Done()
    }

    @Synchronized
    fun createProfile(draft: ProfileDraft, pin: String?, parentPin: String?): ProfileOpResult {
        validateName(draft.name, exceptId = null)?.let { return it }
        if (pin != null && !PinHasher.isValidFormat(pin)) return invalidPin()
        val requirement = requirementToCreate(draft.type)
        if (requirement == AuthRequirement.PARENT_PIN && !auth.hasParentPin()) {
            return ProfileOpResult.Invalid("Set a parent PIN before creating a kids profile")
        }
        check(null, requirement, parentPin)?.let { return it }

        val profile = UserProfile(
            id = newId(),
            name = draft.name.trim(),
            avatar = draft.avatar,
            type = draft.type,
            hasPin = pin != null,
            restrictions = draft.restrictions,
        )
        if (pin != null) auth.setProfilePin(profile.id, pin)
        _profiles.value = _profiles.value + profile
        persist()
        return ProfileOpResult.Done(profile)
    }

    /** Edits name, avatar and (for kids) restrictions. Type is fixed after creation. */
    @Synchronized
    fun updateProfile(profileId: String, draft: ProfileDraft, credential: String?): ProfileOpResult {
        val existing = find(profileId) ?: return ProfileOpResult.Invalid("Profile not found")
        validateName(draft.name, exceptId = profileId)?.let { return it }
        check(existing, requirementToManage(existing), credential)?.let { return it }
        val updated = existing.copy(
            name = draft.name.trim(),
            avatar = draft.avatar,
            restrictions = if (existing.isKids) draft.restrictions else existing.restrictions,
        )
        val oldImage = existing.avatar.customImagePath
        if (oldImage != null && oldImage != updated.avatar.customImagePath) {
            File(oldImage).takeIf { it.startsWith(profilesRoot) }?.delete()
        }
        replace(updated)
        return ProfileOpResult.Done(updated)
    }

    @Synchronized
    fun setProfilePin(profileId: String, newPin: String?, credential: String?): ProfileOpResult {
        val existing = find(profileId) ?: return ProfileOpResult.Invalid("Profile not found")
        if (newPin != null && !PinHasher.isValidFormat(newPin)) return invalidPin()
        check(existing, requirementToManage(existing), credential)?.let { return it }
        if (newPin != null) auth.setProfilePin(profileId, newPin) else auth.removeProfilePin(profileId)
        val updated = existing.copy(hasPin = newPin != null)
        replace(updated)
        return ProfileOpResult.Done(updated)
    }

    @Synchronized
    fun deleteProfile(profileId: String, credential: String?): ProfileOpResult {
        val existing = find(profileId) ?: return ProfileOpResult.Invalid("Profile not found")
        if (_profiles.value.size <= 1) return ProfileOpResult.Invalid("You can't delete the only profile")
        if (_profiles.value.count { !it.isKids } == 1 && !existing.isKids) {
            return ProfileOpResult.Invalid("Keep at least one adult profile")
        }
        check(existing, requirementToManage(existing), credential)?.let { return it }
        auth.removeProfilePin(profileId)
        _profiles.value = _profiles.value.filterNot { it.id == profileId }
        if (lastActiveId == profileId) lastActiveId = null
        persist()
        if (_active.value?.id == profileId) activate(null)
        profileDir(profileId).deleteRecursively()
        existing.avatar.customImagePath?.let(::File)?.takeIf { it.startsWith(profilesRoot) }?.delete()
        return ProfileOpResult.Done()
    }

    fun profileDir(profileId: String): File = File(profilesRoot, profileId)

    /** Copies a user-picked image next to the profile data so the original can move or vanish. */
    fun importAvatarImage(source: File): File {
        val dir = File(profilesRoot, "avatars").apply { mkdirs() }
        val ext = source.extension.lowercase().ifEmpty { "png" }
        val target = File(dir, "${newId()}.$ext")
        source.copyTo(target)
        return target
    }

    private fun storeFor(profileId: String) = JsonKeyStore(File(profileDir(profileId), "datastore.json"))

    private fun activate(profile: UserProfile?) {
        _parentUnlocked.value = false
        onActiveStoreChanged(profile?.let { storeFor(it.id) })
        _active.value = profile
        if (profile != null) {
            lastActiveId = profile.id
            persist()
        }
    }

    private fun blockedByKidsSession(targetId: String): Boolean {
        val current = _active.value
        return current != null && current.isKids && current.id != targetId && !_parentUnlocked.value
    }

    private fun check(profile: UserProfile?, requirement: AuthRequirement, pin: String?): ProfileOpResult? {
        val result = when (requirement) {
            AuthRequirement.NONE -> return null
            AuthRequirement.PROFILE_PIN -> auth.verifyProfilePin(profile!!.id, pin.orEmpty())
            AuthRequirement.PARENT_PIN -> auth.verifyParentPin(pin.orEmpty())
        }
        return if (result == AuthResult.Success) null else ProfileOpResult.AuthFailed(result)
    }

    private fun validateName(name: String, exceptId: String?): ProfileOpResult? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ProfileOpResult.Invalid("Enter a profile name")
        if (trimmed.length > MAX_NAME_LENGTH) return ProfileOpResult.Invalid("Name must be $MAX_NAME_LENGTH characters or fewer")
        if (_profiles.value.any { it.id != exceptId && it.name.equals(trimmed, ignoreCase = true) }) {
            return ProfileOpResult.Invalid("A profile named \"$trimmed\" already exists")
        }
        return null
    }

    private fun invalidPin() =
        ProfileOpResult.Invalid("PIN must be ${PinHasher.MIN_LENGTH}-${PinHasher.MAX_LENGTH} digits")

    private fun find(id: String) = _profiles.value.find { it.id == id }

    private fun replace(updated: UserProfile) {
        _profiles.value = _profiles.value.map { if (it.id == updated.id) updated else it }
        if (_active.value?.id == updated.id) _active.value = updated
        persist()
    }

    private fun persist() {
        repository.save(ProfilesDocument(profiles = _profiles.value, lastActiveId = lastActiveId))
    }

    private fun newId() = UUID.randomUUID().toString()

    companion object {
        const val MAX_NAME_LENGTH = 24
    }
}
