package com.lagradost.cloudstream3.desktop.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.desktop.profile.AuthResult
import com.lagradost.cloudstream3.desktop.profile.ProfileOpResult
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.profile.UserProfile
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class EditorTarget(val profile: UserProfile?, val credential: String?)

/**
 * "Who's watching?" gallery: click to switch, hover pencil to edit, + to add.
 * Shown at launch when nobody is signed in, and from the dock with [onBack] set,
 * where Esc or clicking the current profile returns to what you were doing.
 * [onOpenSettings] adds a Settings button; settings has no dock icon of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSelectScreen(onBack: (() -> Unit)? = null, onOpenSettings: (() -> Unit)? = null) {
    val manager = Profiles.manager
    val profiles by manager.profiles.collectAsState()
    val active by manager.active.collectAsState()
    val scope = rememberCoroutineScope()
    val authPrompt = rememberAuthPrompt()
    var editing by remember { mutableStateOf<EditorTarget?>(null) }
    var signingInto by remember { mutableStateOf<UserProfile?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var newPinFor by remember { mutableStateOf<MissingPin?>(null) }
    var parentPinFor by remember { mutableStateOf<MissingPin?>(null) }

    editing?.let { target ->
        Box(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 40.dp, bottom = 20.dp)) {
            ProfileEditor(target.profile, target.credential, onClose = { editing = null })
        }
        return
    }

    /** True when the profile can't be used until a PIN is set; opens the right dialog for it. */
    fun promptForMissingPin(profile: UserProfile, thenSignIn: Boolean): Boolean = when {
        manager.needsNewPin(profile) -> { newPinFor = MissingPin(profile, thenSignIn); true }
        manager.needsParentPin(profile) -> { parentPinFor = MissingPin(profile, thenSignIn); true }
        else -> false
    }

    fun switchTo(profile: UserProfile) {
        when {
            profile.id == active?.id -> onBack?.invoke()
            promptForMissingPin(profile, thenSignIn = true) -> Unit
            profile.hasPin -> signingInto = profile
            else -> scope.launch {
                val result = withContext(Dispatchers.Default) { manager.signIn(profile.id, null) }
                notice = result.errorText()
            }
        }
    }

    fun edit(profile: UserProfile) {
        if (promptForMissingPin(profile, thenSignIn = false)) return
        authPrompt.request(manager.requirementToManage(profile), profile.id, "Edit ${profile.name}") { cred ->
            editing = EditorTarget(profile, cred)
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (onBack != null && event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onBack(); true
                } else false
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Text("Who's watching?", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.widthIn(max = 760.dp)
            ) {
                profiles.forEach { profile ->
                    ProfileTile(
                        profile = profile,
                        isCurrent = profile.id == active?.id,
                        onClick = { switchTo(profile) },
                        onEdit = { edit(profile) },
                    )
                }
                AddProfileTile(onClick = { editing = EditorTarget(null, null) })
            }
            onOpenSettings?.let { SettingsButton(it) }
            notice?.let { Text(it, color = DesktopUi.TextMuted) }
        }
    }

    authPrompt.Render()

    signingInto?.let { profile ->
        PinEntryDialog(
            title = profile.name,
            verify = { pin ->
                when (val result = manager.signIn(profile.id, pin)) {
                    is ProfileOpResult.Done -> AuthResult.Success
                    is ProfileOpResult.AuthFailed -> result.result
                    is ProfileOpResult.Invalid -> AuthResult.InvalidFormat
                }
            },
            onSuccess = { signingInto = null },
            onDismiss = { signingInto = null },
        )
    }

    // After a restore from backup: PINs aren't backed up, so the profile gets a new one.
    newPinFor?.let { pending ->
        CreatePinDialog(
            title = "Set a new PIN for ${pending.profile.name}",
            message = "PINs aren't included in backups, so this profile needs a new one.",
            save = { pin -> manager.resetLostPin(pending.profile.id, pin).errorText() },
            onSaved = { pin ->
                newPinFor = null
                if (pending.thenSignIn) {
                    scope.launch {
                        val result = withContext(Dispatchers.Default) { manager.signIn(pending.profile.id, pin) }
                        notice = result.errorText()
                    }
                } else {
                    notice = "New PIN set for ${pending.profile.name}."
                }
            },
            onDismiss = { newPinFor = null },
        )
    }

    // Kids profiles can't be left without a parent PIN, so one must exist before they're used.
    parentPinFor?.let { pending ->
        CreatePinDialog(
            title = "Set a parent PIN",
            message = "${pending.profile.name} is a kids profile. A parent PIN is needed to leave it or change it. PINs aren't included in backups.",
            save = { pin -> manager.setParentPin(pin, null).errorText() },
            onSaved = {
                parentPinFor = null
                if (pending.thenSignIn) {
                    scope.launch {
                        val result = withContext(Dispatchers.Default) { manager.signIn(pending.profile.id, null) }
                        notice = result.errorText()
                    }
                } else {
                    notice = "Parent PIN set."
                }
            },
            onDismiss = { parentPinFor = null },
        )
    }
}

private data class MissingPin(val profile: UserProfile, val thenSignIn: Boolean)

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, DesktopUi.Divider, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text("Settings", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ProfileTile(profile: UserProfile, isCurrent: Boolean, onClick: () -> Unit, onEdit: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        modifier = Modifier
            .width(124.dp)
            .hoverable(interaction)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            ProfileAvatar(
                profile.avatarPresetId, 100.dp,
                selected = isCurrent,
                contentDescription = profile.name,
                modifier = Modifier.scale(if (hovered) 1.05f else 1f)
            )
            if (hovered) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(32.dp)
                        .border(3.dp, Color.Black, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit ${profile.name}", tint = Color.Black, modifier = Modifier.size(15.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (profile.hasPin) {
                Icon(Icons.Default.Lock, contentDescription = "PIN protected", tint = DesktopUi.TextMuted, modifier = Modifier.size(14.dp))
            }
            Text(profile.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            profile.isKids -> Text(
                "KIDS · ${profile.restrictions.ratingCeiling.label}",
                color = Color(0xFFFFCF6B),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF2B2414))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
            isCurrent -> Text("Current", color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun AddProfileTile(onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(124.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(104.dp).clip(CircleShape).background(DesktopUi.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = DesktopUi.TextMuted, modifier = Modifier.size(40.dp))
            }
        }
        Text("Add profile", color = DesktopUi.TextMuted)
    }
}
