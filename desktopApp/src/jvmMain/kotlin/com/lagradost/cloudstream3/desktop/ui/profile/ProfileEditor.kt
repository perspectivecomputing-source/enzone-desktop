package com.lagradost.cloudstream3.desktop.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.desktop.profile.AuthRequirement
import com.lagradost.cloudstream3.desktop.profile.ContentRestrictions
import com.lagradost.cloudstream3.desktop.profile.ProfileAvatar
import com.lagradost.cloudstream3.desktop.profile.ProfileDraft
import com.lagradost.cloudstream3.desktop.profile.ProfileManager
import com.lagradost.cloudstream3.desktop.profile.ProfileOpResult
import com.lagradost.cloudstream3.desktop.profile.ProfileType
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.profile.RatingCeiling
import com.lagradost.cloudstream3.desktop.profile.UserProfile
import com.lagradost.cloudstream3.desktop.profile.PinHasher
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings
import com.lagradost.cloudstream3.desktop.storage.DesktopSettings.isRealProvider
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import com.lagradost.cloudstream3.desktop.ui.components.PillTab
import com.lagradost.cloudstream3.desktop.ui.enzoneTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun ProfileOpResult.errorText(): String? = when (this) {
    is ProfileOpResult.Done -> null
    is ProfileOpResult.AuthFailed -> authMessage(result)
    is ProfileOpResult.Invalid -> message
}

private enum class PinDialogKind { ParentSetup, SetProfilePin }

/**
 * Create ([existing] == null) or edit a profile. [initialCredential] is the PIN that
 * already satisfied [ProfileManager.requirementToManage] when the editor was opened.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditor(existing: UserProfile?, initialCredential: String?, onClose: () -> Unit) {
    val manager = Profiles.manager
    val scope = rememberCoroutineScope()
    val authPrompt = rememberAuthPrompt()
    val creating = existing == null
    val profileCount = manager.profiles.collectAsState().value.size

    var credential by remember { mutableStateOf(initialCredential) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var avatar by remember { mutableStateOf(existing?.avatar ?: ProfileAvatar(presetIndex = profileCount % AVATAR_PRESET_COUNT)) }
    var type by remember { mutableStateOf(existing?.type ?: ProfileType.ADULT) }
    var restrictions by remember { mutableStateOf(existing?.restrictions ?: ContentRestrictions()) }
    var hasPin by remember { mutableStateOf(existing?.hasPin ?: false) }
    var requirePin by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf<PinDialogKind?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val providerNames = remember {
        APIHolder.allProviders
            .filter { api -> api.isRealProvider() && !(api.supportedTypes.isNotEmpty() && api.supportedTypes.all { it == TvType.NSFW }) }
            .map { it.name }
            .distinct()
            .sorted()
    }
    val typeOptions = remember { DesktopSettings.mediaTypeOptions.filter { it != TvType.NSFW }.map { it.name } }

    fun run(op: () -> ProfileOpResult, onDone: () -> Unit) {
        busy = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.Default) { op() }
            busy = false
            if (result is ProfileOpResult.Done) onDone() else error = result.errorText()
        }
    }

    fun draft() = ProfileDraft(name, avatar, type, restrictions)

    fun createWith(parentPin: String?) {
        val pin = if (requirePin) newPin else null
        run({ manager.createProfile(draft(), pin, parentPin) }, onClose)
    }

    fun save() {
        if (existing != null) {
            run({ manager.updateProfile(existing.id, draft(), credential) }, onClose)
            return
        }
        if (requirePin) {
            error = when {
                !PinHasher.isValidFormat(newPin) -> authMessage(com.lagradost.cloudstream3.desktop.profile.AuthResult.InvalidFormat)
                newPin != confirmPin -> "PINs don't match."
                else -> null
            }
            if (error != null) return
        }
        val requirement = manager.requirementToCreate(type)
        if (requirement == AuthRequirement.PARENT_PIN && !manager.hasParentPin()) {
            pinDialog = PinDialogKind.ParentSetup
            return
        }
        authPrompt.request(requirement, null, "Parent PIN required") { createWith(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                if (creating) "Add profile" else "Edit profile",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
        }

        EditorCard("Name & avatar") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ProfileAvatarImage(avatar, name.ifBlank { "?" }, 88.dp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ProfileManager.MAX_NAME_LENGTH); error = null },
                    label = { Text("Profile name") },
                    singleLine = true,
                    colors = enzoneTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(AVATAR_PRESET_COUNT) { index ->
                    val preset = ProfileAvatar(presetIndex = index)
                    ProfileAvatarImage(
                        preset, name.ifBlank { "?" }, 48.dp,
                        selected = avatar == preset,
                        modifier = Modifier.clickable { avatar = preset }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            pickImageFile()?.let { file ->
                                runCatching { manager.importAvatarImage(file) }
                                    .onSuccess { avatar = ProfileAvatar(customImagePath = it.absolutePath) }
                                    .onFailure { error = "Couldn't use that image." }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (avatar.customImagePath != null) {
                        ProfileAvatarImage(avatar, name, 48.dp, selected = true)
                    } else {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Choose image", tint = DesktopUi.TextMuted)
                    }
                }
            }
        }

        EditorCard("Profile type") {
            if (creating) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillTab("Adult", selected = type == ProfileType.ADULT, onClick = { type = ProfileType.ADULT })
                    PillTab("Kids", selected = type == ProfileType.KIDS, onClick = { type = ProfileType.KIDS })
                }
            } else {
                Text(if (type == ProfileType.KIDS) "Kids" else "Adult", color = Color.White)
            }
            Text(
                if (type == ProfileType.KIDS)
                    "Only parent-approved providers, categories and ratings. Settings, extensions and switching profiles need the parent PIN."
                else "Full access to every installed provider.",
                color = DesktopUi.TextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            if (!creating) {
                Text("A profile's type can't be changed. Create a new profile instead.", color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }

        EditorCard("PIN") {
            if (creating) {
                EditorToggle("Require a PIN to open this profile", requirePin) { requirePin = it; error = null }
                if (requirePin) {
                    PinTextField(newPin, { newPin = it }, "PIN (${PinHasher.MIN_LENGTH}-${PinHasher.MAX_LENGTH} digits)")
                    PinTextField(confirmPin, { confirmPin = it }, "Confirm PIN")
                }
            } else {
                Text(if (hasPin) "This profile is protected by a PIN." else "Anyone can open this profile.", color = DesktopUi.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillTab(if (hasPin) "Change PIN" else "Add PIN", selected = false, onClick = { pinDialog = PinDialogKind.SetProfilePin })
                    if (hasPin) {
                        PillTab("Remove PIN", selected = false, onClick = {
                            run({ manager.setProfilePin(existing!!.id, null, credential) }) {
                                hasPin = false
                                if (!existing.isKids) credential = null
                            }
                        })
                    }
                }
            }
        }

        if (type == ProfileType.KIDS) {
            EditorCard("Kids restrictions") {
                Text("Highest rating", color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RatingCeiling.entries.forEach { ceiling ->
                        PillTab(ceiling.label, selected = restrictions.ratingCeiling == ceiling, onClick = {
                            restrictions = restrictions.copy(ratingCeiling = ceiling)
                        })
                    }
                }
                Text(restrictions.ratingCeiling.description, color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodySmall)
                EditorToggle("Show titles without a rating", restrictions.allowUnrated) {
                    restrictions = restrictions.copy(allowUnrated = it)
                }

                Text("Categories", color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    typeOptions.forEach { option ->
                        PillTab(option, selected = option in restrictions.allowedTypes, onClick = {
                            restrictions = restrictions.copy(allowedTypes = restrictions.allowedTypes.toggle(option))
                        })
                    }
                }

                Text("Approved providers", color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelMedium)
                if (providerNames.isEmpty()) {
                    Text("No providers installed yet. Install extensions from an adult profile first.", color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodySmall)
                } else {
                    if (restrictions.allowedProviders.isEmpty()) {
                        Text("Nothing is approved yet, so Home and Search will be empty.", color = Color(0xFFFFB86B), style = MaterialTheme.typography.bodySmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        providerNames.forEach { provider ->
                            PillTab(provider, selected = provider in restrictions.allowedProviders, onClick = {
                                restrictions = restrictions.copy(allowedProviders = restrictions.allowedProviders.toggle(provider))
                            })
                        }
                    }
                }
            }
        }

        error?.let { Text(it, color = Color(0xFFFF6B6B)) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = ::save,
                enabled = !busy && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text(if (busy) "Saving…" else if (creating) "Create profile" else "Save changes", fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onClose) { Text("Cancel", color = DesktopUi.TextMuted) }
            Spacer(Modifier.weight(1f))
            if (!creating) {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete profile", color = Color(0xFFFF6B6B)) }
            }
        }
    }

    authPrompt.Render()

    when (pinDialog) {
        PinDialogKind.ParentSetup -> CreatePinDialog(
            title = "Create a parent PIN",
            message = "Parents use this PIN to manage kids profiles and to unlock settings while a kids profile is open.",
            save = { manager.setParentPin(it, null).errorText() },
            onSaved = { pin -> pinDialog = null; createWith(pin) },
            onDismiss = { pinDialog = null },
        )
        PinDialogKind.SetProfilePin -> CreatePinDialog(
            title = if (hasPin) "Change PIN" else "Add PIN",
            save = { manager.setProfilePin(existing!!.id, it, credential).errorText() },
            onSaved = { pin ->
                pinDialog = null
                hasPin = true
                if (existing?.isKids == false) credential = pin
            },
            onDismiss = { pinDialog = null },
        )
        null -> Unit
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = DesktopUi.SurfaceCard,
            title = { Text("Delete ${existing.name}?", color = Color.White) },
            text = { Text("Its library, watch history and search history are removed from this Mac.", color = DesktopUi.TextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    run({ manager.deleteProfile(existing.id, credential) }, onClose)
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = DesktopUi.TextMuted) } }
        )
    }
}

private fun Set<String>.toggle(value: String): Set<String> = if (value in this) this - value else this + value

@Composable
private fun EditorCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DesktopUi.SurfaceCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Color.White)
            content()
        }
    }
}

@Composable
private fun EditorToggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color(0xFFD1D5DB),
                uncheckedTrackColor = Color(0xFF333333)
            )
        )
    }
}

@Composable
private fun PinTextField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(PinHasher.MAX_LENGTH)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        colors = enzoneTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Native NSOpenPanel; only the picked file is exposed to the app. Call on the UI thread. */
private fun pickImageFile(): File? {
    val dialog = FileDialog(null as Frame?, "Choose a profile picture", FileDialog.LOAD).apply {
        setFilenameFilter { _, n -> n.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") } }
        isVisible = true
    }
    val file = dialog.file ?: return null
    return File(dialog.directory, file)
}
