package com.lagradost.cloudstream3.desktop.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.desktop.profile.AuthRequirement
import com.lagradost.cloudstream3.desktop.profile.AuthResult
import com.lagradost.cloudstream3.desktop.profile.PinHasher
import com.lagradost.cloudstream3.desktop.profile.ProfileAvatar
import com.lagradost.cloudstream3.desktop.profile.KidsRatingGate
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.profile.TouchIdGate
import com.lagradost.cloudstream3.desktop.profile.TouchIdUnlock
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import com.lagradost.cloudstream3.desktop.ui.components.PillTab
import com.lagradost.cloudstream3.desktop.ui.enzoneTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign

const val AVATAR_PRESET_COUNT = 7

private val avatarCache = mutableMapOf<String, ImageBitmap?>()

private fun loadAvatar(avatar: ProfileAvatar): ImageBitmap? {
    val key = avatar.customImagePath ?: "preset:${avatar.presetIndex}"
    return synchronized(avatarCache) {
        avatarCache.getOrPut(key) {
            avatar.customImagePath?.let { path ->
                runCatching { File(path).inputStream().use { loadImageBitmap(it) } }.getOrNull()
            } ?: runCatching {
                val index = avatar.presetIndex.mod(AVATAR_PRESET_COUNT)
                useResource("avatars/avatar_$index.jpg") { loadImageBitmap(it) }
            }.getOrNull()
        }
    }
}

@Composable
fun ProfileAvatarImage(
    avatar: ProfileAvatar,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val bitmap = remember(avatar) { loadAvatar(avatar) }
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(DesktopUi.SurfaceElevated)
            .then(if (selected) Modifier.border(2.dp, Color.White, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

fun authMessage(result: AuthResult): String = when (result) {
    AuthResult.Success -> ""
    AuthResult.InvalidFormat -> "PIN must be ${PinHasher.LENGTH} digits."
    is AuthResult.Incorrect -> "Incorrect PIN. ${result.attemptsBeforeLockout} attempts left before a short lockout."
    is AuthResult.LockedOut -> "Too many incorrect attempts. Try again in ${result.retryInSeconds}s."
}

@Composable
private fun PinField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter(Char::isDigit).take(PinHasher.LENGTH)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        colors = enzoneTextFieldColors(),
        modifier = modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                onSubmit(); true
            } else false
        }
    )
}

/**
 * Asks for an existing PIN. Layout G: centered [title], four cells, full-width Unlock.
 * [verify] runs off the UI thread (PBKDF2 is deliberately slow).
 */
@Composable
fun PinEntryDialog(
    title: String,
    message: String? = null,
    verify: (String) -> AuthResult,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
    secondaryAction: Pair<String, () -> Unit>? = null,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun submit() {
        if (busy || pin.length != PinHasher.LENGTH) return
        val attempt = pin
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.Default) { verify(attempt) }
            busy = false
            if (result == AuthResult.Success) {
                onSuccess(attempt)
            } else {
                pin = ""
                error = authMessage(result)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesktopUi.SurfaceCard,
        title = null,
        text = {
            Column(
                modifier = Modifier.width(300.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                message?.let {
                    Text(it, color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                PinCells(
                    pin = pin,
                    focus = focus,
                    onChange = { pin = it; error = null },
                    onSubmit = ::submit,
                )
                error?.let {
                    Text(it, color = Color(0xFFFF6B6B), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Button(
                    onClick = ::submit,
                    enabled = !busy && pin.length == PinHasher.LENGTH,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color(0xFF2A2A2A),
                        disabledContentColor = Color(0xFF6A6A72),
                    ),
                ) {
                    Text(if (busy) "Checking…" else "Unlock")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    secondaryAction?.let { (label, action) ->
                        TextButton(onClick = action) { Text(label, color = Color.White) }
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel", color = DesktopUi.TextMuted) }
                }
            }
        },
        confirmButton = {},
        dismissButton = null,
    )
}

/**
 * The PIN as [PinHasher.LENGTH] cells. A hidden text field takes the digits, so typing, paste and
 * Enter work the same as a normal field. Clicking the cells focuses it again.
 */
@Composable
private fun PinCells(
    pin: String,
    focus: FocusRequester,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.clickable(interactionSource = interaction, indication = null) { focus.requestFocus() },
    ) {
        BasicTextField(
            value = pin,
            onValueChange = { input -> onChange(input.filter(Char::isDigit).take(PinHasher.LENGTH)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            cursorBrush = SolidColor(Color.Transparent),
            textStyle = TextStyle(color = Color.Transparent),
            modifier = Modifier
                .size(1.dp)
                .alpha(0f)
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                        onSubmit(); true
                    } else false
                },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(PinHasher.LENGTH) { index ->
                val isNext = index == pin.length
                Box(
                    modifier = Modifier
                        .size(width = 60.dp, height = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1A1A))
                        .border(1.dp, if (isNext) Color(0xFF5A5A62) else Color.Transparent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (index < pin.length) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                    }
                }
            }
        }
    }
}

/**
 * Profile unlock. When this Mac has Touch ID set up, the system Touch ID sheet opens straight away
 * and the app shows nothing of its own. The PIN dialog appears only when Touch ID is unavailable,
 * fails, or the user picks "Use PIN" on the system sheet. Parent-PIN prompts do not come through here.
 */
@Composable
fun ProfileUnlockDialog(
    profileName: String,
    touchId: TouchIdGate,
    signInWithTouchId: () -> TouchIdUnlock,
    verifyPin: (String) -> AuthResult,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit = {},
) {
    var showPin by remember { mutableStateOf(false) }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    var touchAvailable by remember { mutableStateOf(false) }
    var request by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun beginTouchId() {
        val id = ++request
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { signInWithTouchId() }
            if (outcome is TouchIdUnlock.SignedIn) {
                onSuccess()
                return@launch
            }
            if (id != request) return@launch
            when (outcome) {
                is TouchIdUnlock.SignedIn -> Unit
                TouchIdUnlock.ChoosePin, TouchIdUnlock.Unavailable -> showPin = true
                TouchIdUnlock.Cancelled -> onDismiss()
                is TouchIdUnlock.Failed -> {
                    pinMessage = outcome.message
                    showPin = true
                }
                is TouchIdUnlock.Blocked -> {
                    onNotice(outcome.message)
                    onDismiss()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        touchAvailable = withContext(Dispatchers.IO) { touchId.available() }
        if (touchAvailable) beginTouchId() else showPin = true
    }
    DisposableEffect(Unit) {
        onDispose { touchId.cancel() }
    }

    if (showPin) {
        PinEntryDialog(
            title = profileName,
            message = pinMessage,
            verify = verifyPin,
            onSuccess = { onSuccess() },
            onDismiss = onDismiss,
            secondaryAction = if (touchAvailable) "Use Touch ID" to {
                showPin = false
                pinMessage = null
                beginTouchId()
            } else null,
        )
    }
}

/**
 * New PIN with confirmation. [save] runs off the UI thread and returns an error message,
 * or null on success, after which [onSaved] runs on the UI thread.
 */
@Composable
fun CreatePinDialog(
    title: String,
    message: String? = null,
    save: (String) -> String?,
    onSaved: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun submit() {
        if (busy) return
        error = when {
            !PinHasher.isValidFormat(pin) -> authMessage(AuthResult.InvalidFormat)
            pin != confirm -> "PINs don't match."
            else -> null
        }
        if (error != null) return
        val newPin = pin
        busy = true
        scope.launch {
            val failure = withContext(Dispatchers.Default) { save(newPin) }
            busy = false
            if (failure == null) onSaved(newPin) else error = failure
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesktopUi.SurfaceCard,
        title = { Text(title, color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                message?.let { Text(it, color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodyMedium) }
                PinField(pin, { pin = it; error = null }, "New PIN (${PinHasher.LENGTH} digits)", ::submit, Modifier.focusRequester(focus))
                PinField(confirm, { confirm = it; error = null }, "Confirm PIN", ::submit)
                error?.let { Text(it, color = Color(0xFFFF6B6B), style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !busy) { Text(if (busy) "Saving…" else "Save PIN", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = DesktopUi.TextMuted) } }
    )
}

/**
 * Collects whatever credential an action needs, then runs it with that credential
 * (null when none is required). Call [Render] once in the hosting composable.
 */
class AuthPromptState {
    private class Pending(
        val requirement: AuthRequirement,
        val profileId: String?,
        val title: String,
        val onGranted: (String?) -> Unit,
    )

    private var pending by mutableStateOf<Pending?>(null)

    fun request(requirement: AuthRequirement, profileId: String?, title: String, onGranted: (String?) -> Unit) {
        if (requirement == AuthRequirement.NONE) onGranted(null)
        else pending = Pending(requirement, profileId, title, onGranted)
    }

    @Composable
    fun Render() {
        val p = pending ?: return
        PinEntryDialog(
            title = p.title,
            message = if (p.requirement == AuthRequirement.PARENT_PIN) "Enter the parent PIN." else null,
            verify = { Profiles.manager.verify(p.requirement, p.profileId, it) },
            onSuccess = { pin -> pending = null; p.onGranted(pin) },
            onDismiss = { pending = null },
        )
    }
}

@Composable
fun rememberAuthPrompt(): AuthPromptState = remember { AuthPromptState() }

/** Hides [content] in kids profiles until the parent PIN is entered for this session. */
@Composable
fun ParentalGate(featureName: String, content: @Composable () -> Unit) {
    val active by Profiles.manager.active.collectAsState()
    val unlocked by Profiles.manager.parentUnlocked.collectAsState()
    if (active?.isKids != true || unlocked) {
        content()
        return
    }
    var asking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = DesktopUi.TextMuted, modifier = Modifier.size(40.dp))
            Text("Ask a parent", color = Color.White, style = MaterialTheme.typography.titleLarge)
            Text("$featureName is locked in kids profiles.", color = DesktopUi.TextMuted)
            PillTab(label = "Enter parent PIN", selected = true, onClick = { asking = true })
        }
    }
    if (asking) {
        PinEntryDialog(
            title = "Parent PIN",
            verify = { Profiles.manager.unlockParentalControls(it) },
            onSuccess = { asking = false },
            onDismiss = { asking = false },
        )
    }
}

/**
 * Titles a kids profile may see from [items]. Adult profiles get [items] back unchanged.
 * Starts rating loads for anything unknown; the list refreshes as each rating lands.
 */
@Composable
fun rememberKidsVisible(provider: MainAPI, items: List<SearchResponse>): List<SearchResponse> {
    val active by Profiles.manager.active.collectAsState()
    if (active?.isKids != true) return items
    val version by KidsRatingGate.version.collectAsState()
    LaunchedEffect(provider.name, items) {
        KidsRatingGate.prefetch(provider, items.map { it.url })
    }
    return remember(items, version, active?.id) {
        items.filter { KidsRatingGate.isVisible(provider, it.url, it.type) }
    }
}

/** Continue Watching for kids: entries whose provider is enabled for this profile and whose show passes the rating rules. */
@Composable
fun rememberKidsHistory(entries: List<WatchHistory>, providers: List<MainAPI>): List<WatchHistory> {
    val active by Profiles.manager.active.collectAsState()
    if (active?.isKids != true) return entries
    val version by KidsRatingGate.version.collectAsState()
    val byName = providers.associateBy { it.name }
    LaunchedEffect(entries, providers) {
        entries.groupBy { it.apiName }.forEach { (name, group) ->
            byName[name]?.let { provider -> KidsRatingGate.prefetch(provider, group.map { it.showUrl }) }
        }
    }
    return remember(entries, version, active?.id, providers) {
        entries.filter { entry ->
            val provider = byName[entry.apiName] ?: return@filter false
            KidsRatingGate.isVisible(provider, entry.showUrl, null)
        }
    }
}
