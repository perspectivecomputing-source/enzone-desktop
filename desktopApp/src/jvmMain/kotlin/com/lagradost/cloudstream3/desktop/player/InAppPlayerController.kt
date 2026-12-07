package com.lagradost.cloudstream3.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.utils.ExtractorLink
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.media.MediaSlaveType
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat

/**
 * LibVLC player that paints frames into Compose [ImageBitmap]s so overlays stay clickable.
 */
class InAppPlayerController private constructor(
    private val factory: MediaPlayerFactory,
    private val mediaPlayer: EmbeddedMediaPlayer,
) {
    private val released = AtomicBoolean(false)
    private val lastPosSec = AtomicLong(0)
    private val durationSec = AtomicLong(0)
    private val frameWidth = AtomicInteger(0)
    private val frameHeight = AtomicInteger(0)
    private val lastFrameAt = AtomicLong(0)

    var videoFrame by mutableStateOf<ImageBitmap?>(null)
        private set

    private val renderCallback = object : RenderCallbackAdapter() {
        override fun onDisplay(mediaPlayer: MediaPlayer, rgbBuffer: IntArray) {
            val w = frameWidth.get()
            val h = frameHeight.get()
            if (w <= 0 || h <= 0 || rgbBuffer.size < w * h) return

            val now = System.nanoTime()
            // Cap UI frame pushes ~30fps so Compose stays responsive under overlays.
            if (now - lastFrameAt.get() < 33_000_000L) return
            lastFrameAt.set(now)

            // Fresh BufferedImage each push — reusing one can yield a blank Skia texture.
            val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            image.setRGB(0, 0, w, h, rgbBuffer, 0, w)
            val bitmap = image.toComposeImageBitmap()
            if (SwingUtilities.isEventDispatchThread()) {
                videoFrame = bitmap
            } else {
                SwingUtilities.invokeLater { videoFrame = bitmap }
            }
        }
    }

    private val bufferFormatCallback = object : BufferFormatCallbackAdapter() {
        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): RV32BufferFormat {
            frameWidth.set(sourceWidth)
            frameHeight.set(sourceHeight)
            renderCallback.setBuffer(IntArray(sourceWidth * sourceHeight))
            return RV32BufferFormat(sourceWidth, sourceHeight)
        }
    }

    init {
        val surface = factory.videoSurfaces().newVideoSurface(bufferFormatCallback, renderCallback, true)
        mediaPlayer.videoSurface().set(surface)
    }

    fun play(
        link: ExtractorLink,
        subtitles: List<String>,
        history: WatchHistory,
        onError: (String) -> Unit = {},
        onPlaying: () -> Unit = {},
    ): Result<Unit> {
        if (!VlcNative.ensureDiscovered()) {
            return Result.failure(
                IllegalStateException(
                    "LibVLC not found. Install VLC (https://www.videolan.org/) so Enzone can play video in-app."
                )
            )
        }

        val validated = PlayerLinkHandler.validate(link).getOrElse {
            return Result.failure(it)
        }

        val latest = DesktopDataStore.getLastWatched(history.parentId) ?: history
        val startSec = PlayerLinkHandler.resumeStartSeconds(latest.position, latest.duration)

        val options = mutableListOf<String>()
        validated.headers.forEach { (key, value) ->
            when (key.lowercase()) {
                "user-agent" -> options += ":http-user-agent=$value"
                "referer" -> options += ":http-referrer=$value"
                else -> options += ":http-extra-headers=$key: $value"
            }
        }
        subtitles.filter { it.isNotBlank() }.forEach { sub ->
            options += ":sub-file=$sub"
        }
        if (startSec > 0) {
            options += ":start-time=$startSec"
        }
        options += ":network-caching=3000"
        options += ":http-reconnect=true"

        mediaPlayer.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) {
                onPlaying()
            }

            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
                lastPosSec.set((newTime / 1000L).coerceAtLeast(0L))
            }

            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
                if (newLength > 0) {
                    durationSec.set((newLength / 1000L).coerceAtLeast(0L))
                }
            }

            override fun error(mediaPlayer: MediaPlayer) {
                onError("Playback error — the stream may be blocked or unsupported.")
            }
        })

        val ok = mediaPlayer.media().play(validated.url, *options.toTypedArray())
        if (!ok) {
            return Result.failure(IllegalStateException("Could not start media: ${validated.displayTitle}"))
        }
        return Result.success(Unit)
    }

    fun play() {
        if (released.get()) return
        mediaPlayer.controls().play()
    }

    fun pause() {
        if (released.get()) return
        mediaPlayer.controls().setPause(true)
    }

    fun isPlaying(): Boolean = !released.get() && mediaPlayer.status().isPlaying

    fun seekToFraction(fraction: Float) {
        if (released.get()) return
        val len = mediaPlayer.status().length()
        if (len <= 0) return
        mediaPlayer.controls().setTime((len * fraction.coerceIn(0f, 1f)).toLong())
    }

    fun seekBySeconds(deltaSec: Long) {
        if (released.get()) return
        val current = mediaPlayer.status().time()
        val len = mediaPlayer.status().length().coerceAtLeast(0L)
        val next = (current + deltaSec * 1000L).coerceIn(0L, if (len > 0) len else Long.MAX_VALUE)
        mediaPlayer.controls().setTime(next)
    }

    fun setVolumeFraction(fraction: Float) {
        if (released.get()) return
        mediaPlayer.audio().setVolume((fraction.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100))
    }

    fun isMuted(): Boolean = !released.get() && mediaPlayer.audio().isMute

    fun setMuted(muted: Boolean) {
        if (released.get()) return
        mediaPlayer.audio().setMute(muted)
    }

    fun toggleMute() {
        if (released.get()) return
        mediaPlayer.audio().setMute(!mediaPlayer.audio().isMute)
    }

    fun playbackRate(): Float {
        if (released.get()) return 1f
        return mediaPlayer.status().rate().coerceIn(0.25f, 3f)
    }

    fun setPlaybackRate(rate: Float) {
        if (released.get()) return
        mediaPlayer.controls().setRate(rate.coerceIn(0.25f, 3f))
    }

    /** Embedded / sideloaded tracks available from LibVLC after playback starts. */
    data class MediaTrack(val id: Int, val name: String)

    fun audioTracks(): List<MediaTrack> {
        if (released.get()) return emptyList()
        return runCatching {
            mediaPlayer.audio().trackDescriptions()
                ?.mapIndexed { index, desc ->
                    val name = desc.description()?.trim().orEmpty()
                        .ifBlank { "Audio ${index + 1}" }
                    MediaTrack(desc.id(), name)
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun currentAudioTrackId(): Int {
        if (released.get()) return -1
        return runCatching { mediaPlayer.audio().track() }.getOrDefault(-1)
    }

    fun setAudioTrack(id: Int) {
        if (released.get()) return
        runCatching { mediaPlayer.audio().setTrack(id) }
    }

    fun subtitleTracks(): List<MediaTrack> {
        if (released.get()) return emptyList()
        return runCatching {
            mediaPlayer.subpictures().trackDescriptions()
                ?.mapIndexed { index, desc ->
                    val name = desc.description()?.trim().orEmpty()
                        .ifBlank { "Subtitle ${index + 1}" }
                    MediaTrack(desc.id(), name)
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun currentSubtitleTrackId(): Int {
        if (released.get()) return -1
        return runCatching { mediaPlayer.subpictures().track() }.getOrDefault(-1)
    }

    /** Pass -1 to disable subtitles. */
    fun setSubtitleTrack(id: Int) {
        if (released.get()) return
        runCatching { mediaPlayer.subpictures().setTrack(id) }
    }

    /** Sideload an external subtitle URL/file without restarting playback. */
    fun setSubtitleUri(uri: String) {
        if (released.get() || uri.isBlank()) return
        runCatching { mediaPlayer.subpictures().setSubTitleUri(uri) }
    }

    fun disableSubtitles() {
        setSubtitleTrack(-1)
    }

    /** Subtitle files LibVLC attached as slaves. The callback surface never draws these. */
    fun subtitleSlaveUris(): List<String> {
        if (released.get()) return emptyList()
        return runCatching {
            mediaPlayer.media().slaves().get()
                .filter { it.type() == MediaSlaveType.SUBTITLE }
                .map { it.uri() }
                .filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun positionFraction(): Float {
        if (released.get()) return 0f
        val len = mediaPlayer.status().length()
        if (len <= 0) return 0f
        return (mediaPlayer.status().time().toDouble() / len.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun currentPositionSeconds(): Long = lastPosSec.get()

    fun currentPositionMillis(): Long {
        if (released.get()) return lastPosSec.get() * 1000L
        return runCatching { mediaPlayer.status().time().coerceAtLeast(0L) }
            .getOrDefault(lastPosSec.get() * 1000L)
    }

    fun durationSeconds(): Long {
        val dur = durationSec.get()
        if (dur > 0) return dur
        if (released.get()) return 0L
        return (mediaPlayer.status().length() / 1000L).coerceAtLeast(0L)
    }

    fun currentPositionLabel(): String = formatTime(currentPositionSeconds())

    fun labelForFraction(fraction: Float): String {
        val dur = durationSeconds()
        return formatTime((dur * fraction.coerceIn(0f, 1f)).toLong())
    }

    fun saveProgress(history: WatchHistory) {
        val pos = lastPosSec.get()
        var dur = durationSec.get()
        if (dur <= 0 && !released.get()) {
            dur = (mediaPlayer.status().length() / 1000L).coerceAtLeast(0L)
        }
        if (dur >= PlayerLinkHandler.MIN_DURATION_TO_SAVE_SECONDS && pos > 0) {
            DesktopDataStore.setLastWatched(history.copy(position = pos, duration = dur))
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        try {
            mediaPlayer.controls().stop()
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer.release()
        } catch (_: Throwable) {
        }
        try {
            factory.release()
        } catch (_: Throwable) {
        }
        videoFrame = null
    }

    companion object {
        suspend fun createReady(): Result<InAppPlayerController> = withContext(Dispatchers.IO) {
            if (!VlcNative.ensureDiscovered()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "LibVLC not found. Install VLC so Enzone can play video inside the app."
                    )
                )
            }
            try {
                // vdummy is required so frames go to the callback surface (Compose ImageBitmap).
                // Without it, VLC often plays audio only and never paints video on macOS/desktop.
                val factory = MediaPlayerFactory(
                    "--quiet",
                    "--intf=dummy",
                    "--vout=vdummy",
                    "--no-video-title-show",
                    "--no-osd",
                    "--no-snapshot-preview",
                    "--avcodec-hw=none",
                )
                val player = factory.mediaPlayers().newEmbeddedMediaPlayer()
                Result.success(InAppPlayerController(factory, player))
            } catch (t: Throwable) {
                Result.failure(
                    IllegalStateException("Could not start LibVLC: ${t.message ?: t.javaClass.simpleName}")
                )
            }
        }

        fun formatTime(totalSec: Long): String {
            val s = totalSec.coerceAtLeast(0)
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
        }
    }

    private fun formatTime(totalSec: Long): String = Companion.formatTime(totalSec)
}
