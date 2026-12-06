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
import com.lagradost.cloudstream3.desktop.profile.AuthRequirement
import com.lagradost.cloudstream3.desktop.profile.AuthResult
import com.lagradost.cloudstream3.desktop.profile.ProfileOpResult
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.profile.UserProfile
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class EditorTarget(val profile: UserProfile?, val credential: String?)

private enum class ParentPinStep { Create, Change }

/**
 * "Who's watching?" gallery: click to switch, hover pencil to edit, + to add.
 * Shown at launch when nobody is signed in, and from the dock with [onBack] set,
 * where Esc or clicking the current profile returns to what you were doing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSelectScreen(onBack: (() -> Unit)? = null) {
    val manager = Profiles.manager
    val profiles by manager.profiles.collectAsState()
    val active by manager.active.collectAsState()
    val scope = rememberCoroutineScope()
    val authPrompt = rememberAuthPrompt()
    var editing by remember { mutableStateOf<EditorTarget?>(null) }
    var signingInto by remember { mutableStateOf<UserProfile?>(null) }
    var parentStep by remember { mutableStateOf<ParentPinStep?>(null) }
    var parentCredential by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    editing?.let { target ->
        Box(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 40.dp, bottom = 20.dp)) {
            ProfileEditor(target.profile, target.credential, onClose = { editing = null })
        }
        return
    }

    fun switchTo(profile: UserProfile) {
        when {
            profile.id == active?.id -> onBack?.invoke()
            profile.hasPin -> signingInto = profile
            else -> scope.launch {
                val result = withContext(Dispatchers.Default) { manager.signIn(profile.id, null) }
                notice = result.errorText()
            }
        }
    }

    fun edit(profile: UserProfile) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        if (manager.hasParentPin()) {
                            authPrompt.request(AuthRequirement.PARENT_PIN, null, "Current parent PIN") { cred ->
                                parentCredential = cred
                                parentStep = ParentPinStep.Change
                            }
                        } else {
                            parentStep = ParentPinStep.Create
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DesktopUi.Divider),
                ) {
                    Text(if (manager.hasParentPin()) "Change parent PIN" else "Set parent PIN", color = Color.White)
                }
                active?.takeIf { onBack != null }?.let { current ->
                    EscHint("back to ${current.name}")
                }
            }
            notice?.let { Text(it, color = DesktopUi.TextMuted) }
        }
    }

    authPrompt.Render()

    signingInto?.let { profile ->
        PinEntryDialog(
            title = "Enter PIN for ${profile.name}",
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

    parentStep?.let { step ->
        CreatePinDialog(
            title = if (step == ParentPinStep.Create) "Set parent PIN" else "New parent PIN",
            message = "Needed to create or edit kids profiles, and to leave or unlock settings inside one.",
            save = { manager.setParentPin(it, parentCredential).errorText() },
            onSaved = {
                parentStep = null
                parentCredential = null
                notice = "Parent PIN saved."
            },
            onDismiss = { parentStep = null; parentCredential = null },
        )
    }
}

@Composable
private fun EscHint(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "esc",
            color = DesktopUi.TextMuted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .border(1.dp, DesktopUi.Divider, RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
        Text(label, color = DesktopUi.TextMuted, style = MaterialTheme.typography.labelMedium)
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
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .then(if (isCurrent) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                ProfileAvatarImage(
                    profile.avatar, profile.name,
                    if (isCurrent) 100.dp else 104.dp,
                    modifier = Modifier.scale(if (hovered) 1.05f else 1f)
                )
            }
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
