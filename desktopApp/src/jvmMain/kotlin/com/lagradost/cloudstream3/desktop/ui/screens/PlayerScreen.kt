package com.lagradost.cloudstream3.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.desktop.player.InAppPlayerController
import com.lagradost.cloudstream3.desktop.player.SubtitleCue
import com.lagradost.cloudstream3.desktop.player.SubtitleCues
import com.lagradost.cloudstream3.desktop.player.SubtitleLoader
import com.lagradost.cloudstream3.desktop.player.PlayerLinkHandler
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.ui.DesktopFullscreen
import com.lagradost.cloudstream3.desktop.ui.DesktopWindowController
import com.lagradost.cloudstream3.desktop.ui.NavController
import com.lagradost.cloudstream3.desktop.ui.WindowChrome
import com.lagradost.cloudstream3.desktop.ui.WindowCloseHandler
import com.lagradost.cloudstream3.desktop.ui.components.DesktopUi
import com.lagradost.cloudstream3.utils.ExtractorLink
import java.awt.Frame
import java.awt.GraphicsEnvironment
import javax.swing.SwingUtilities
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ControlGlass = Color(0xCC2A2A2A)

/** Shared left/right inset so the top controls line up with the progress bar. */
private val PlayerInset = 18.dp
private val CenterButtonBg = Color(0xB31A1A1A)
private val MenuPanel = Color(0xF0141414)

/** Scrubber row: equal time columns + shared center band with the capsule track. */
private val ScrubberRowHeight = 22.dp
private val ScrubberTimeWidth = 56.dp
private val ScrubberGap = 10.dp
private val ScrubberTimeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 11.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
)

private data class ProviderSubtitle(
    val lang: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

private sealed class SubtitleSelection {
    data object Off : SubtitleSelection()
    data class External(val url: String, val headers: Map<String, String> = emptyMap()) : SubtitleSelection()
    data class Embedded(val id: Int) : SubtitleSelection()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ComposePlayerScreen(
    navController: NavController,
    provider: MainAPI,
    dataUrl: String,
    history: WatchHistory,
) {
    val sources = remember { mutableStateListOf<ExtractorLink>() }
    val providerSubtitles = remember { mutableStateListOf<ProviderSubtitle>() }
    var activeLink by remember { mutableStateOf<ExtractorLink?>(null) }
    var resolving by remember { mutableStateOf(true) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    var controller by remember { mutableStateOf<InAppPlayerController?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var volume by remember { mutableFloatStateOf(1f) }
    var rate by remember { mutableFloatStateOf(1f) }
    var currentTime by remember { mutableStateOf("0:00") }
    var remainingTime by remember { mutableStateOf("-0:00") }
    var scrubbing by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var fullscreen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var sourceMenuOpen by remember { mutableStateOf(false) }
    var tracksMenuOpen by remember { mutableStateOf(false) }
    var audioMenuOpen by remember { mutableStateOf(false) }
    var subtitleSelection by remember { mutableStateOf<SubtitleSelection>(SubtitleSelection.Off) }
    var subtitleCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var captionText by remember { mutableStateOf<String?>(null) }
    var vlcAudioTracks by remember { mutableStateOf<List<InAppPlayerController.MediaTrack>>(emptyList()) }
    var vlcSubtitleTracks by remember { mutableStateOf<List<InAppPlayerController.MediaTrack>>(emptyList()) }
    var currentAudioTrackId by remember { mutableStateOf(-1) }
    var currentSubtitleTrackId by remember { mutableStateOf(-1) }

    val focusRequester = remember { FocusRequester() }
    val clipboard = LocalClipboardManager.current
    val link = activeLink
    val title = remember(history, link) {
        history.showName.ifBlank { link?.name.orEmpty() }.ifBlank { "Playback" }
    }

    fun bumpInteraction() {
        lastInteraction = System.currentTimeMillis()
        controlsVisible = true
    }

    // Survives minimize / window restore so we don't snap back to the first stream.
    var pinnedSourceUrl by rememberSaveable(dataUrl) { mutableStateOf<String?>(null) }

    fun selectSource(next: ExtractorLink) {
        if (next.url == activeLink?.url) {
            sourceMenuOpen = false
            return
        }
        controller?.saveProgress(history)
        pinnedSourceUrl = next.url
        activeLink = next
        sourceMenuOpen = false
        bumpInteraction()
    }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying()) player.pause() else player.play()
        playing = player.isPlaying()
        bumpInteraction()
    }

    fun seekBy(delta: Long) {
        controller?.seekBySeconds(delta)
        bumpInteraction()
    }

    fun nudgeVolume(delta: Float) {
        val next = (volume + delta).coerceIn(0f, 1f)
        volume = next
        muted = false
        controller?.setMuted(false)
        controller?.setVolumeFraction(next)
        bumpInteraction()
    }

    fun toggleMute() {
        controller?.toggleMute()
        muted = controller?.isMuted() == true
        bumpInteraction()
    }

    fun setRate(next: Float) {
        controller?.setPlaybackRate(next)
        rate = next
        speedMenuOpen = false
        bumpInteraction()
    }

    fun refreshMediaTracks() {
        val player = controller ?: return
        vlcAudioTracks = player.audioTracks()
        vlcSubtitleTracks = player.subtitleTracks()
        currentAudioTrackId = player.currentAudioTrackId()
        currentSubtitleTrackId = player.currentSubtitleTrackId()
    }

    fun closeSettingMenus() {
        sourceMenuOpen = false
        tracksMenuOpen = false
        audioMenuOpen = false
        speedMenuOpen = false
    }

    fun selectSubtitle(next: SubtitleSelection) {
        subtitleSelection = next
        when (next) {
            SubtitleSelection.Off -> controller?.disableSubtitles()
            is SubtitleSelection.External -> controller?.setSubtitleUri(next.url)
            is SubtitleSelection.Embedded -> controller?.setSubtitleTrack(next.id)
        }
        refreshMediaTracks()
        tracksMenuOpen = false
        bumpInteraction()
    }

    fun selectAudioTrack(id: Int) {
        controller?.setAudioTrack(id)
        currentAudioTrackId = id
        audioMenuOpen = false
        bumpInteraction()
    }

    fun playerWindow(): Frame? =
        DesktopWindowController.composeWindow
            ?: KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame

    fun toggleFullscreen() {
        val window = playerWindow() ?: run {
            DesktopDebugLog.warn("player", "toggleFullscreen: no window")
            return
        }
        DesktopDebugLog.selection("player.toggleFullscreen current=$fullscreen")
        fullscreen = DesktopFullscreen.toggle(window)
        DesktopDebugLog.playerFullscreen = fullscreen
        bumpInteraction()
    }

    fun emergencyUnlockWindow() {
        val window = playerWindow()
        DesktopDebugLog.warn("player", "emergencyUnlock")
        DesktopFullscreen.forceUnlock(window)
        fullscreen = false
        DesktopDebugLog.playerFullscreen = false
        bumpInteraction()
    }

    /** Leave player → details. Never block the UI thread or quit the app. */
    fun leavePlayer() {
        DesktopDebugLog.selection("player.leave -> Details")
        fullscreen = false
        DesktopDebugLog.playerFullscreen = false
        val window = DesktopWindowController.composeWindow
            ?: KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? java.awt.Frame
        val player = controller
        // Navigate first so a slow window restore can't freeze the click.
        navController.goBack()
        SwingUtilities.invokeLater {
            runCatching {
                window?.isAlwaysOnTop = false
                if (window != null) DesktopFullscreen.exit(window)
            }
            runCatching { player?.saveProgress(history) }
        }
    }

    fun enterPip() {
        val window = playerWindow() ?: return
        if (fullscreen) {
            DesktopFullscreen.exit(window)
            fullscreen = false
        }
        window.isAlwaysOnTop = false
        val max = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        val w = (max.width * 0.36).toInt().coerceAtLeast(480)
        val h = (w * 9 / 16)
        window.extendedState = Frame.NORMAL
        window.setBounds(max.x + max.width - w - 24, max.y + max.height - h - 48, w, h)
        // Keep movable; always-on-top + undecorated often freezes drag after minimize/restore.
        window.isAlwaysOnTop = false
        bumpInteraction()
    }

    val onTogglePlay by rememberUpdatedState(newValue = { togglePlay() })
    val onSeekBy by rememberUpdatedState(newValue = { delta: Long -> seekBy(delta) })
    val onNudgeVolume by rememberUpdatedState(newValue = { delta: Float -> nudgeVolume(delta) })
    val onToggleMute by rememberUpdatedState(newValue = { toggleMute() })
    val onToggleFullscreen by rememberUpdatedState(newValue = { toggleFullscreen() })
    val onEmergencyUnlock by rememberUpdatedState(newValue = { emergencyUnlockWindow() })
    val onLeavePlayer by rememberUpdatedState(newValue = { leavePlayer() })
    val isFullscreen by rememberUpdatedState(fullscreen)
    val latestCues by rememberUpdatedState(subtitleCues)

    // Resolve streams; auto-start the first valid link as soon as it arrives.
    // SnapshotStateList must only be mutated on the main thread — IO callbacks hop via channels.
    LaunchedEffect(dataUrl) {
        resolving = true
        resolveError = null
        sources.clear()
        providerSubtitles.clear()
        subtitleSelection = SubtitleSelection.Off
        activeLink = null
        DesktopDebugLog.info("player", "resolve start dataUrl=${dataUrl.take(120)}")
        val linkChannel = Channel<ExtractorLink>(Channel.UNLIMITED)
        val subChannel = Channel<ProviderSubtitle>(Channel.UNLIMITED)
        try {
            val consumerSubs = launch {
                for (sub in subChannel) {
                    if (providerSubtitles.none { it.url == sub.url }) {
                        providerSubtitles.add(sub)
                        if (subtitleSelection is SubtitleSelection.Off) {
                            subtitleSelection = SubtitleSelection.External(sub.url, sub.headers)
                        }
                        DesktopDebugLog.selection(
                            "subtitle + ${sub.lang} total=${providerSubtitles.size}"
                        )
                    }
                }
            }
            val consumerLinks = launch {
                for (found in linkChannel) {
                    if (sources.none { it.url == found.url }) {
                        sources.add(found)
                        DesktopDebugLog.selection("source + ${found.name} (${sources.size})")
                    }
                    val pinned = pinnedSourceUrl
                    val matchesPin = pinned == null || found.url == pinned
                    if (activeLink == null && matchesPin && PlayerLinkHandler.validate(found).isSuccess) {
                        activeLink = found
                        pinnedSourceUrl = found.url
                        DesktopDebugLog.info("player", "autoplay ${found.name}")
                    }
                }
            }
            withContext(Dispatchers.IO) {
                try {
                    provider.loadLinks(
                        data = dataUrl,
                        isCasting = false,
                        subtitleCallback = { sub: SubtitleFile ->
                            val url = sub.url.trim()
                            if (url.isNotBlank()) {
                                val lang = sub.lang.trim().ifBlank { "Unknown" }
                                subChannel.trySend(ProviderSubtitle(lang, url, sub.headers.orEmpty()))
                            }
                        },
                        callback = { found: ExtractorLink ->
                            linkChannel.trySend(found)
                        }
                    )
                } finally {
                    linkChannel.close()
                    subChannel.close()
                }
            }
            consumerSubs.join()
            consumerLinks.join()
            if (activeLink == null) {
                val snapshot = sources.toList()
                val pinned = pinnedSourceUrl
                val fallback = snapshot.firstOrNull { pinned != null && it.url == pinned }
                    ?: snapshot.firstOrNull { PlayerLinkHandler.validate(it).isSuccess }
                    ?: snapshot.firstOrNull()
                if (fallback != null) {
                    activeLink = fallback
                    DesktopDebugLog.info("player", "fallback autoplay ${fallback.name}")
                } else {
                    resolveError = "No streams found for this episode."
                    loading = false
                    DesktopDebugLog.warn("player", "no streams found")
                }
            }
        } catch (e: Throwable) {
            DesktopDebugLog.error("player", "resolve failed: ${e.message}", e)
            e.printStackTrace()
            if (activeLink == null) {
                resolveError = e.message ?: "Couldn't find streams."
                loading = false
            }
        } finally {
            resolving = false
            DesktopDebugLog.info(
                "player",
                "resolve done sources=${sources.size} subs=${providerSubtitles.size} active=${activeLink?.name}"
            )
        }
    }

    DisposableEffect(Unit) {
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val dispatcher = KeyEventDispatcher { e ->
            if (e.id != AwtKeyEvent.KEY_PRESSED || e.isConsumed) return@KeyEventDispatcher false
            when (e.keyCode) {
                AwtKeyEvent.VK_SPACE, AwtKeyEvent.VK_K -> {
                    onTogglePlay()
                    true
                }
                AwtKeyEvent.VK_LEFT, AwtKeyEvent.VK_J -> {
                    onSeekBy(-10)
                    true
                }
                AwtKeyEvent.VK_RIGHT, AwtKeyEvent.VK_L -> {
                    onSeekBy(10)
                    true
                }
                AwtKeyEvent.VK_UP -> {
                    onNudgeVolume(0.05f)
                    true
                }
                AwtKeyEvent.VK_DOWN -> {
                    onNudgeVolume(-0.05f)
                    true
                }
                AwtKeyEvent.VK_M -> {
                    onToggleMute()
                    true
                }
                AwtKeyEvent.VK_F -> {
                    onToggleFullscreen()
                    true
                }
                AwtKeyEvent.VK_ESCAPE -> {
                    if (isFullscreen) {
                        onToggleFullscreen()
                        true
                    } else {
                        onLeavePlayer()
                        true
                    }
                }
                // Ctrl+Shift+U — emergency unlock if expand mode ever wedges input
                AwtKeyEvent.VK_U -> {
                    if (e.isControlDown && e.isShiftDown) {
                        onEmergencyUnlock()
                        true
                    } else false
                }
                else -> false
            }
        }
        manager.addKeyEventDispatcher(dispatcher)
        WindowCloseHandler.interceptor = {
            onLeavePlayer()
            true
        }
        onDispose {
            if (WindowCloseHandler.interceptor != null) {
                WindowCloseHandler.interceptor = null
            }
            manager.removeKeyEventDispatcher(dispatcher)
            val window = DesktopWindowController.composeWindow
            val player = controller
            controller = null
            SwingUtilities.invokeLater {
                runCatching { window?.isAlwaysOnTop = false }
                if (window != null && DesktopFullscreen.isActive()) {
                    runCatching { DesktopFullscreen.exit(window) }
                }
                runCatching { player?.saveProgress(history) }
                runCatching { player?.release() }
            }
        }
    }

    LaunchedEffect(link?.url) {
        val playLink = link ?: return@LaunchedEffect
        loading = true
        error = null
        vlcAudioTracks = emptyList()
        vlcSubtitleTracks = emptyList()
        currentAudioTrackId = -1
        currentSubtitleTrackId = -1
        val previous = controller
        controller = null
        previous?.release()

        val created = InAppPlayerController.createReady()
        if (created.isFailure) {
            error = created.exceptionOrNull()?.message
            loading = false
            return@LaunchedEffect
        }
        val player = created.getOrThrow()
        controller = player
        player.setVolumeFraction(volume)
        player.setPlaybackRate(rate)
        val initialSubs = when (val sel = subtitleSelection) {
            is SubtitleSelection.External -> listOf(sel.url)
            else -> emptyList()
        }
        val start = player.play(
            link = playLink,
            subtitles = initialSubs,
            history = history,
            onError = { msg ->
                error = msg
                loading = false
            },
            onPlaying = {
                loading = false
                playing = true
            }
        )
        if (start.isFailure) {
            error = start.exceptionOrNull()?.message
            loading = false
        }
        delay(500)
        refreshMediaTracks()
        when (val sel = subtitleSelection) {
            is SubtitleSelection.External -> player.setSubtitleUri(sel.url)
            is SubtitleSelection.Embedded -> player.setSubtitleTrack(sel.id)
            SubtitleSelection.Off -> Unit
        }
        focusRequester.requestFocus()
    }

    // Sideload provider CC that arrives after playback already started.
    LaunchedEffect(subtitleSelection, controller) {
        val player = controller ?: return@LaunchedEffect
        when (val sel = subtitleSelection) {
            is SubtitleSelection.External -> {
                player.setSubtitleUri(sel.url)
                delay(400)
                refreshMediaTracks()
            }
            is SubtitleSelection.Embedded -> {
                player.setSubtitleTrack(sel.id)
                refreshMediaTracks()
            }
            SubtitleSelection.Off -> Unit
        }
    }

    // The callback video surface never blends LibVLC subpictures, so captions are drawn from the file.
    LaunchedEffect(subtitleSelection, activeLink?.url, controller) {
        val sel = subtitleSelection
        if (sel is SubtitleSelection.Off) {
            subtitleCues = emptyList()
            captionText = null
            return@LaunchedEffect
        }
        val headers = buildMap {
            putAll(activeLink?.headers.orEmpty())
            if (sel is SubtitleSelection.External) putAll(sel.headers)
        }
        val url = when (sel) {
            is SubtitleSelection.External -> sel.url
            is SubtitleSelection.Embedded -> {
                val player = controller
                var slaves = player?.subtitleSlaveUris().orEmpty()
                if (slaves.isEmpty() && player != null) {
                    delay(700)
                    slaves = player.subtitleSlaveUris()
                }
                val embedded = vlcSubtitleTracks.filter { it.id >= 0 }
                val index = embedded.indexOfFirst { it.id == sel.id }
                slaves.getOrNull(index) ?: slaves.singleOrNull()
            }
            SubtitleSelection.Off -> null
        }
        if (url.isNullOrBlank()) {
            subtitleCues = emptyList()
            if (sel is SubtitleSelection.Embedded) {
                DesktopDebugLog.info("player", "embedded caption has no text file to draw")
            }
            return@LaunchedEffect
        }
        val cues = withContext(Dispatchers.IO) {
            runCatching { SubtitleLoader.load(url, headers) }.getOrDefault(emptyList())
        }
        if (!isActive) return@LaunchedEffect
        subtitleCues = cues
        DesktopDebugLog.info("player", "caption cues=${cues.size}")
    }

    LaunchedEffect(controller) {
        val player = controller ?: return@LaunchedEffect
        while (isActive) {
            if (!scrubbing) {
                position = player.positionFraction()
                currentTime = player.currentPositionLabel()
                remainingTime = remainingLabel(player.currentPositionSeconds(), player.durationSeconds())
            }
            playing = player.isPlaying()
            muted = player.isMuted()
            rate = player.playbackRate()
            captionText = SubtitleCues.textAt(latestCues, player.currentPositionMillis())
            delay(250)
        }
    }

    LaunchedEffect(controller, playing, tracksMenuOpen, audioMenuOpen) {
        if (controller == null) return@LaunchedEffect
        while (isActive) {
            if (playing || tracksMenuOpen || audioMenuOpen) {
                refreshMediaTracks()
            }
            delay(if (tracksMenuOpen || audioMenuOpen) 800 else 2000)
        }
    }

    LaunchedEffect(playing, lastInteraction, scrubbing, speedMenuOpen, sourceMenuOpen, tracksMenuOpen, audioMenuOpen, error) {
        if (error != null || !playing || scrubbing || speedMenuOpen || sourceMenuOpen || tracksMenuOpen || audioMenuOpen) {
            controlsVisible = true
            return@LaunchedEffect
        }
        while (isActive) {
            delay(350)
            if (System.currentTimeMillis() - lastInteraction > 2800) {
                controlsVisible = false
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .semantics {
                contentDescription =
                    "Video player. Space or K play pause. J or Left rewind. L or Right forward. M mute. F fullscreen."
            }
            .onPointerEvent(PointerEventType.Move) { bumpInteraction() }
            .onPointerEvent(PointerEventType.Press) {
                bumpInteraction()
                focusRequester.requestFocus()
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar, Key.K, Key.MediaPlayPause -> {
                        togglePlay()
                        true
                    }
                    Key.DirectionLeft, Key.J -> {
                        seekBy(-10)
                        true
                    }
                    Key.DirectionRight, Key.L -> {
                        seekBy(10)
                        true
                    }
                    Key.DirectionUp -> {
                        nudgeVolume(0.05f)
                        true
                    }
                    Key.DirectionDown -> {
                        nudgeVolume(-0.05f)
                        true
                    }
                    Key.M -> {
                        toggleMute()
                        true
                    }
                    Key.F -> {
                        toggleFullscreen()
                        true
                    }
                    Key.Escape -> {
                        if (fullscreen) {
                            toggleFullscreen()
                            true
                        } else {
                            leavePlayer()
                            true
                        }
                    }
                    else -> false
                }
            }
    ) {
        // Keep status server in sync for background watchers.
        DesktopDebugLog.playerPlaying = playing
        DesktopDebugLog.playerFullscreen = fullscreen
        DesktopDebugLog.playerTitle = title
        val frame = controller?.videoFrame
        if (frame != null && error == null) {
            Image(
                bitmap = frame,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { togglePlay() }
            )
        }

        val caption = captionText
        if (!caption.isNullOrBlank() && error == null && resolveError == null) {
            Text(
                text = caption,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 28.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 80.dp)
                    .padding(bottom = if (controlsVisible || !playing) 168.dp else 56.dp)
                    .widthIn(max = 920.dp)
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if ((loading || (resolving && link == null)) && error == null && resolveError == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = Color.White)
                if (resolving && link == null) {
                    Text(
                        "Finding streams…",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        val displayError = error ?: resolveError
        if (displayError != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
                    .background(Color(0xFF141414), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (resolveError != null) "Couldn't find streams" else "Couldn't play in-app",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(displayError, color = DesktopUi.TextMuted, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { leavePlayer() }) {
                    Text("Back to details", color = Color.White)
                }
            }
        }

        AnimatedVisibility(
            visible = (controlsVisible || !playing) && displayError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                // Soft vignette
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.45f),
                                0.28f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                )

                // Top bar — back sits under the traffic lights; volume shares this row.
                // Left and right edges match the progress bar.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = PlayerInset,
                            end = PlayerInset,
                            top = WindowChrome.titleBarDragHeight + 6.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerPill {
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            description = "Back to details",
                            onClick = { leavePlayer() }
                        )
                    }
                    PlayerPill {
                        GlassIconButton(
                            icon = Icons.Default.PictureInPictureAlt,
                            description = "Picture in picture",
                            onClick = { enterPip() }
                        )
                        GlassIconButton(
                            icon = Icons.Default.Cast,
                            description = "Cast",
                            onClick = { bumpInteraction() }
                        )
                        GlassIconButton(
                            icon = Icons.Default.IosShare,
                            description = "Share",
                            onClick = {
                                link?.url?.let { clipboard.setText(AnnotatedString(it)) }
                                bumpInteraction()
                            }
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    HoverExpandVolume(
                        value = if (muted) 0f else volume,
                        muted = muted,
                        enabled = controller != null,
                        onValueChange = {
                            volume = it
                            muted = false
                            controller?.setMuted(false)
                            controller?.setVolumeFraction(it)
                            bumpInteraction()
                        },
                        onToggleMute = { toggleMute() },
                    )
                }

                // Center transport
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    CenterTransportButton(
                        onClick = { seekBy(-10) },
                        enabled = controller != null,
                        size = 72.dp
                    ) {
                        Icon(
                            Icons.Default.Replay10,
                            contentDescription = "Back 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    CenterTransportButton(
                        onClick = { togglePlay() },
                        enabled = controller != null,
                        size = 92.dp
                    ) {
                        Icon(
                            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    CenterTransportButton(
                        onClick = { seekBy(10) },
                        enabled = controller != null,
                        size = 72.dp
                    ) {
                        Icon(
                            Icons.Default.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom chrome
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = PlayerInset, end = PlayerInset, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Title leading ↔ OptionsBar trailing share this row’s full width with the scrubber.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                title,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 22.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = link?.let { episodeSubtitle(history, it) }.orEmpty()
                            if (subtitle.isNotBlank() && subtitle != title) {
                                Text(
                                    subtitle,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }

                        SourcePill(
                            sourceLabel = link?.name?.takeIf { it.isNotBlank() } ?: "Source",
                            sources = sources.toList(),
                            activeSourceUrl = link?.url,
                            resolving = resolving,
                            sourceMenuOpen = sourceMenuOpen,
                            onOpenSource = {
                                closeSettingMenus()
                                sourceMenuOpen = true
                                bumpInteraction()
                            },
                            onDismissSource = { sourceMenuOpen = false },
                            onSelectSource = { selectSource(it) },
                        )

                        PlayerOptionsBar(
                            tracksActive = subtitleSelection !is SubtitleSelection.Off,
                            tracksAvailable = providerSubtitles.isNotEmpty() ||
                                vlcSubtitleTracks.any { it.id >= 0 },
                            tracksMenuOpen = tracksMenuOpen,
                            providerSubtitles = providerSubtitles.toList(),
                            embeddedSubtitles = vlcSubtitleTracks,
                            subtitleSelection = subtitleSelection,
                            currentSubtitleTrackId = currentSubtitleTrackId,
                            onOpenTracks = {
                                closeSettingMenus()
                                refreshMediaTracks()
                                tracksMenuOpen = true
                                bumpInteraction()
                            },
                            onDismissTracks = { tracksMenuOpen = false },
                            onSelectSubtitle = { selectSubtitle(it) },
                            audioTracks = vlcAudioTracks,
                            linkAudioCount = link?.audioTracks?.size ?: 0,
                            currentAudioTrackId = currentAudioTrackId,
                            audioMenuOpen = audioMenuOpen,
                            onOpenAudio = {
                                closeSettingMenus()
                                refreshMediaTracks()
                                audioMenuOpen = true
                                bumpInteraction()
                            },
                            onDismissAudio = { audioMenuOpen = false },
                            onSelectAudio = { selectAudioTrack(it) },
                            rate = rate,
                            speedMenuOpen = speedMenuOpen,
                            onOpenSpeed = {
                                closeSettingMenus()
                                speedMenuOpen = true
                                bumpInteraction()
                            },
                            onDismissSpeed = { speedMenuOpen = false },
                            onSelectRate = { setRate(it) },
                            fullscreen = fullscreen,
                            controlsEnabled = controller != null,
                            onToggleFullscreen = { toggleFullscreen() },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ScrubberRowHeight),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ScrubberGap)
                    ) {
                        ScrubberTimeLabel(
                            text = currentTime,
                            color = Color.White.copy(alpha = 0.78f),
                            align = TextAlign.Start,
                        )
                        CapsuleSeekBar(
                            value = position,
                            onValueChange = {
                                scrubbing = true
                                position = it
                                val player = controller
                                if (player != null) {
                                    currentTime = player.labelForFraction(it)
                                    remainingTime = remainingLabel(
                                        (player.durationSeconds() * it).toLong(),
                                        player.durationSeconds()
                                    )
                                }
                                bumpInteraction()
                            },
                            onValueChangeFinished = {
                                controller?.seekToFraction(position)
                                scrubbing = false
                                bumpInteraction()
                            },
                            enabled = controller != null,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        ScrubberTimeLabel(
                            text = remainingTime,
                            color = Color.White.copy(alpha = 0.45f),
                            align = TextAlign.End,
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun SourcePill(
    sourceLabel: String,
    sources: List<ExtractorLink>,
    activeSourceUrl: String?,
    resolving: Boolean,
    sourceMenuOpen: Boolean,
    onOpenSource: () -> Unit,
    onDismissSource: () -> Unit,
    onSelectSource: (ExtractorLink) -> Unit,
) {
    Box {
        Surface(
            onClick = onOpenSource,
            enabled = sources.isNotEmpty(),
            shape = RoundedCornerShape(999.dp),
            color = if (sourceMenuOpen) Color.White else Color.White.copy(alpha = 0.14f),
            contentColor = if (sourceMenuOpen) Color.Black else Color.White,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sourceLabel,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
            }
        }
        DropdownMenu(
            expanded = sourceMenuOpen,
            onDismissRequest = onDismissSource,
            containerColor = MenuPanel
        ) {
            MenuSectionLabel("Source")
            sources.forEach { src ->
                val selected = src.url == activeSourceUrl
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    src.name.ifBlank { "Stream" },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val hub = src.source.takeIf { it.isNotBlank() && it != src.name }
                                if (hub != null) {
                                    Text(
                                        hub,
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                qualityLabel(src.quality),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    },
                    onClick = { onSelectSource(src) }
                )
            }
            if (resolving) {
                DropdownMenuItem(
                    text = { Text("Finding more…", color = DesktopUi.TextMuted) },
                    onClick = {},
                    enabled = false
                )
            }
        }
    }
}

/** CC · audio · speed · fullscreen — one glass capsule; trailing edge anchors the scrubber. */
@Composable
private fun PlayerOptionsBar(
    tracksActive: Boolean,
    tracksAvailable: Boolean,
    tracksMenuOpen: Boolean,
    providerSubtitles: List<ProviderSubtitle>,
    embeddedSubtitles: List<InAppPlayerController.MediaTrack>,
    subtitleSelection: SubtitleSelection,
    currentSubtitleTrackId: Int,
    onOpenTracks: () -> Unit,
    onDismissTracks: () -> Unit,
    onSelectSubtitle: (SubtitleSelection) -> Unit,
    audioTracks: List<InAppPlayerController.MediaTrack>,
    linkAudioCount: Int,
    currentAudioTrackId: Int,
    audioMenuOpen: Boolean,
    onOpenAudio: () -> Unit,
    onDismissAudio: () -> Unit,
    onSelectAudio: (Int) -> Unit,
    rate: Float,
    speedMenuOpen: Boolean,
    onOpenSpeed: () -> Unit,
    onDismissSpeed: () -> Unit,
    onSelectRate: (Float) -> Unit,
    fullscreen: Boolean,
    controlsEnabled: Boolean,
    onToggleFullscreen: () -> Unit,
) {
    val selectableAudio = audioTracks.filter { it.id >= 0 }
    val embeddedCc = embeddedSubtitles.filter { it.id >= 0 }

    PlayerPill {
        Box {
            OptionsIconButton(
                icon = Icons.Default.ClosedCaption,
                description = "Tracks / subtitles",
                enabled = controlsEnabled,
                tint = when {
                    tracksActive -> Color.White
                    tracksAvailable -> Color.White.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.4f)
                },
                onClick = onOpenTracks,
            )
            DropdownMenu(
                expanded = tracksMenuOpen,
                onDismissRequest = onDismissTracks,
                containerColor = MenuPanel,
                modifier = Modifier.widthIn(min = 200.dp, max = 280.dp)
            ) {
                MenuSectionLabel("Tracks · CC")
                DropdownMenuItem(
                    text = {
                        Text(
                            "Off",
                            fontWeight = if (subtitleSelection is SubtitleSelection.Off) {
                                FontWeight.Bold
                            } else FontWeight.Normal,
                            color = Color.White
                        )
                    },
                    onClick = { onSelectSubtitle(SubtitleSelection.Off) }
                )
                if (providerSubtitles.isNotEmpty()) {
                    MenuSectionLabel("Subtitles")
                    providerSubtitles.forEach { sub ->
                        val selected = subtitleSelection is SubtitleSelection.External &&
                            subtitleSelection.url == sub.url
                        DropdownMenuItem(
                            text = {
                                Text(
                                    sub.lang,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = Color.White
                                )
                            },
                            onClick = { onSelectSubtitle(SubtitleSelection.External(sub.url, sub.headers)) }
                        )
                    }
                }
                if (embeddedCc.isNotEmpty()) {
                    MenuSectionLabel("Embedded")
                    embeddedCc.forEach { track ->
                        val selected = when (subtitleSelection) {
                            is SubtitleSelection.Embedded -> subtitleSelection.id == track.id
                            else -> currentSubtitleTrackId == track.id &&
                                subtitleSelection !is SubtitleSelection.External
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    track.name,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = Color.White
                                )
                            },
                            onClick = { onSelectSubtitle(SubtitleSelection.Embedded(track.id)) }
                        )
                    }
                }
                if (providerSubtitles.isEmpty() && embeddedCc.isEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "No CC from this source",
                                color = DesktopUi.TextMuted,
                                fontSize = 13.sp
                            )
                        },
                        onClick = {},
                        enabled = false
                    )
                }
            }
        }

        Box {
            OptionsIconButton(
                icon = Icons.Default.GraphicEq,
                description = "Audio",
                enabled = controlsEnabled,
                tint = if (audioMenuOpen) Color.White else Color.White.copy(alpha = 0.9f),
                onClick = onOpenAudio,
            )
            DropdownMenu(
                expanded = audioMenuOpen,
                onDismissRequest = onDismissAudio,
                containerColor = MenuPanel,
                modifier = Modifier.widthIn(min = 180.dp, max = 260.dp)
            ) {
                MenuSectionLabel("Audio")
                if (selectableAudio.isEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (linkAudioCount > 0) {
                                    "Default audio · $linkAudioCount alt file(s)"
                                } else {
                                    "Default audio"
                                },
                                color = Color.White
                            )
                        },
                        onClick = onDismissAudio
                    )
                } else {
                    selectableAudio.forEach { track ->
                        val selected = track.id == currentAudioTrackId
                        DropdownMenuItem(
                            text = {
                                Text(
                                    track.name,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = Color.White
                                )
                            },
                            onClick = { onSelectAudio(track.id) }
                        )
                    }
                }
            }
        }

        Box {
            OptionsIconButton(
                icon = Icons.Default.Speed,
                description = "Speed",
                enabled = controlsEnabled,
                tint = Color.White,
                onClick = onOpenSpeed,
            )
            DropdownMenu(
                expanded = speedMenuOpen,
                onDismissRequest = onDismissSpeed,
                containerColor = MenuPanel
            ) {
                MenuSectionLabel("Speed")
                listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                formatRate(option),
                                fontWeight = if (kotlin.math.abs(rate - option) < 0.01f) {
                                    FontWeight.Bold
                                } else FontWeight.Normal,
                                color = Color.White
                            )
                        },
                        onClick = { onSelectRate(option) }
                    )
                }
            }
        }

        OptionsIconButton(
            icon = if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
            description = if (fullscreen) "Exit fullscreen" else "Fullscreen",
            enabled = controlsEnabled,
            tint = Color.White,
            onClick = onToggleFullscreen,
        )
    }
}

@Composable
private fun OptionsIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(30.dp),
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun MenuSectionLabel(text: String) {
    Text(
        text,
        color = DesktopUi.TextMuted,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun PlayerPill(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(ControlGlass)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun GlassIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun ScrubberTimeLabel(
    text: String,
    color: Color,
    align: TextAlign,
) {
    Box(
        modifier = Modifier
            .width(ScrubberTimeWidth)
            .height(ScrubberRowHeight),
        contentAlignment = when (align) {
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        },
    ) {
        Text(
            text = text,
            color = color,
            style = ScrubberTimeStyle,
            textAlign = align,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Soft capsule seek bar (progress concept E) — 6dp rounded rail; playhead is the fill’s leading edge.
 * Visual track is vertically centered inside the hit area.
 */
@Composable
private fun CapsuleSeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String = "Seek",
) {
    val fraction = value.coerceIn(0f, 1f)
    val trackHeight = 6.dp
    Box(
        modifier = modifier
            .height(ScrubberRowHeight)
            .semantics { this.contentDescription = contentDescription }
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val w = size.width.coerceAtLeast(1)
                            onValueChange((offset.x / w).coerceIn(0f, 1f))
                            onValueChangeFinished()
                        }
                    }.pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { onValueChangeFinished() },
                            onDragCancel = { onValueChangeFinished() },
                        ) { change, _ ->
                            change.consume()
                            val w = size.width.coerceAtLeast(1)
                            onValueChange((change.position.x / w).coerceIn(0f, 1f))
                        }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(trackHeight)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.85f), Color.White)
                    )
                )
        )
    }
}

/** Volume concept E — speaker at rest; soft capsule expands on hover. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HoverExpandVolume(
    value: Float,
    muted: Boolean,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    val expanded = hovered || scrubbing
    val trackWidth by animateDpAsState(
        targetValue = if (expanded) 88.dp else 0.dp,
        animationSpec = tween(220),
        label = "volumeTrackWidth",
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(180),
        label = "volumeTrackAlpha",
    )

    PlayerPill {
        Row(
            modifier = Modifier
                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                .onPointerEvent(PointerEventType.Exit) {
                    if (!scrubbing) hovered = false
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled, onClick = onToggleMute),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    volumeIcon(muted, value),
                    contentDescription = if (muted) "Unmute" else "Mute",
                    tint = Color.White.copy(alpha = if (muted || value <= 0f) 0.55f else 1f),
                    modifier = Modifier.size(15.dp),
                )
            }
            CapsuleSeekBar(
                value = value,
                onValueChange = {
                    scrubbing = true
                    hovered = true
                    onValueChange(it)
                },
                onValueChangeFinished = { scrubbing = false },
                enabled = enabled && expanded,
                contentDescription = "Volume",
                modifier = Modifier
                    .width(trackWidth)
                    .clipToBounds()
                    .graphicsLayer { alpha = trackAlpha },
            )
        }
    }
}

@Composable
private fun CenterTransportButton(
    onClick: () -> Unit,
    enabled: Boolean,
    size: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(CenterButtonBg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private fun episodeSubtitle(history: WatchHistory, link: ExtractorLink): String {
    val season = history.season
    val episode = history.episode
    return when {
        season != null && episode != null -> {
            val epName = link.name.takeIf { it.isNotBlank() && !it.equals(history.showName, ignoreCase = true) }
            if (epName != null) "Episode $episode: $epName" else "Season $season · Episode $episode"
        }
        episode != null -> {
            val epName = link.name.takeIf { it.isNotBlank() }
            if (epName != null) "Episode $episode: $epName" else "Episode $episode"
        }
        else -> link.name.takeIf { it.isNotBlank() && !it.equals(history.showName, ignoreCase = true) }.orEmpty()
    }
}

private fun remainingLabel(positionSec: Long, durationSec: Long): String {
    if (durationSec <= 0L) return "-0:00"
    val left = (durationSec - positionSec).coerceAtLeast(0L)
    return "-${InAppPlayerController.formatTime(left)}"
}

private fun volumeIcon(muted: Boolean, volume: Float) = when {
    muted || volume <= 0.001f -> Icons.AutoMirrored.Filled.VolumeOff
    volume < 0.35f -> Icons.AutoMirrored.Filled.VolumeMute
    volume < 0.7f -> Icons.AutoMirrored.Filled.VolumeDown
    else -> Icons.AutoMirrored.Filled.VolumeUp
}

private fun formatRate(rate: Float): String {
    val rounded = (rate * 100).toInt() / 100f
    return if (rounded == rounded.toInt().toFloat()) "${rounded.toInt()}x" else "${rounded}x"
}

private fun qualityLabel(quality: Int): String = when {
    quality <= 0 -> ""
    quality in 1..9 -> quality.toString()
    else -> "${quality}p"
}
