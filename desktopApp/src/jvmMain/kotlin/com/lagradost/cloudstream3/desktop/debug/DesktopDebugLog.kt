package com.lagradost.cloudstream3.desktop.debug

import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rolling file + in-memory log for player / UI diagnostics.
 * Consumed by [DesktopDebugServer] and background watchers.
 */
object DesktopDebugLog {
    private val started = AtomicBoolean(false)
    private val ring = ConcurrentLinkedQueue<String>()
    private const val MAX_RING = 2000
    private val lock = Any()
    private val stamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    @Volatile
    var currentScreen: String = "unknown"

    @Volatile
    var playerPlaying: Boolean = false

    @Volatile
    var playerFullscreen: Boolean = false

    @Volatile
    var playerTitle: String = ""

    @Volatile
    var lastSelection: String = ""

    val logFile: File by lazy {
        File(PlatformPaths.logsDir, "enzone-debug.log")
    }

    fun ensureStarted() {
        if (!started.compareAndSet(false, true)) return
        PlatformPaths.logsDir.mkdirs()
        info("boot", "debug log started path=${logFile.absolutePath}")
    }

    fun info(tag: String, message: String) = write("INFO", tag, message, null)

    fun warn(tag: String, message: String) = write("WARN", tag, message, null)

    fun error(tag: String, message: String, throwable: Throwable? = null) =
        write("ERROR", tag, message, throwable)

    fun selection(what: String) {
        lastSelection = what
        info("selection", what)
    }

    fun tail(limit: Int = 200): List<String> {
        val all = ring.toList()
        if (all.size <= limit) return all
        return all.takeLast(limit)
    }

    fun statusJson(): String {
        val esc = { s: String ->
            s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        }
        return buildString {
            append("{")
            append("\"screen\":\"").append(esc(currentScreen)).append("\",")
            append("\"playerPlaying\":").append(playerPlaying).append(",")
            append("\"playerFullscreen\":").append(playerFullscreen).append(",")
            append("\"playerTitle\":\"").append(esc(playerTitle)).append("\",")
            append("\"lastSelection\":\"").append(esc(lastSelection)).append("\",")
            append("\"logFile\":\"").append(esc(logFile.absolutePath)).append("\",")
            append("\"logLines\":").append(ring.size)
            append("}")
        }
    }

    private fun write(level: String, tag: String, message: String, throwable: Throwable?) {
        ensureStarted()
        val line = buildString {
            append(stamp.format(Instant.now()))
            append(' ')
            append(level)
            append(' ')
            append('[')
            append(tag)
            append("] ")
            append(message)
            if (throwable != null) {
                append(" :: ")
                append(throwable.javaClass.simpleName)
                append(": ")
                append(throwable.message ?: "")
            }
        }
        println(line)
        ring.add(line)
        while (ring.size > MAX_RING) ring.poll()
        synchronized(lock) {
            runCatching {
                logFile.appendText(line + "\n")
                if (throwable != null) {
                    logFile.appendText(throwable.stackTraceToString() + "\n")
                }
            }
        }
    }
}
