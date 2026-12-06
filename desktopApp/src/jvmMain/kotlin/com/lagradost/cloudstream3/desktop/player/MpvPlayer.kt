package com.lagradost.cloudstream3.desktop.player

import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit

object MpvPlayer {

    suspend fun play(link: ExtractorLink, subtitles: List<String>, history: WatchHistory): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val validated = PlayerLinkHandler.validate(link).getOrElse {
                    return@withContext Result.failure(it)
                }

                val latest = DesktopDataStore.getLastWatched(history.parentId) ?: history
                val startSec = PlayerLinkHandler.resumeStartSeconds(latest.position, latest.duration)

                val isWindows = PlatformPaths.currentOS == PlatformPaths.OS.WINDOWS
                val mpvExecutable = resolveMpvExecutable(isWindows)
                    ?: return@withContext Result.failure(
                        IllegalStateException("MPV not found. Place mpv.exe in the mpv/ folder or install MPV on PATH.")
                    )

                val mpvConfig = PlayerLinkHandler.writeMpvConfig(validated.headers, subtitles)
                val urlTarget = if (validated.useUrlFile) {
                    PlayerLinkHandler.writeUrlListFile("cloudstream_mpv_url_", validated.displayTitle, validated.url)
                } else null

                val pipeName = "enzone-mpv-${UUID.randomUUID()}"
                val ipcPath = if (isWindows) {
                    "\\\\.\\pipe\\$pipeName"
                } else {
                    val sock = File(PlatformPaths.cacheDir, "$pipeName.sock")
                    sock.delete()
                    sock.absolutePath
                }

                val args = mutableListOf<String>()
                args.add(mpvExecutable.absolutePath)
                args.add("--include=${mpvConfig.absolutePath}")
                args.add("--input-ipc-server=$ipcPath")
                args.add("--save-position-on-quit")
                args.add("--keep-open=yes")
                args.add("--autofit=75%")
                args.add("--force-window=yes")
                args.add("--tls-verify=no")
                args.add("--ytdl=no")

                when (validated.streamKind) {
                    PlayerLinkHandler.StreamKind.HLS -> args.add("--hls-bitrate=max")
                    PlayerLinkHandler.StreamKind.DASH -> args.add("--demuxer-lavf-o=reconnect=1,reconnect_streamed=1")
                    PlayerLinkHandler.StreamKind.PROGRESSIVE -> { /* default demuxer */ }
                }

                if (startSec > 0) {
                    args.add("--start=$startSec")
                }

                if (urlTarget != null) {
                    args.add("--playlist=${urlTarget.absolutePath}")
                } else {
                    args.add(validated.url)
                }

                val logFile = File(PlatformPaths.logsDir, "mpv-last-run.log")
                logFile.parentFile?.mkdirs()
                logFile.appendText(
                    buildString {
                        appendLine("=== MPV LAUNCH ${System.currentTimeMillis()} ===")
                        appendLine("Title: ${validated.displayTitle}")
                        appendLine("Kind: ${validated.streamKind}")
                        appendLine("Resume: ${startSec}s (stored ${latest.position}/${latest.duration})")
                        appendLine("Headers: ${validated.headers.keys}")
                        appendLine("Command: ${args.joinToString(" ")}")
                        appendLine()
                    }
                )

                val mpvDir = mpvExecutable.parentFile
                val process = ProcessBuilder(args)
                    .directory(mpvDir)
                    .redirectErrorStream(true)
                    .start()

                val output = StringBuilder()
                GlobalScope.launch(Dispatchers.IO) {
                    try {
                        process.inputStream.bufferedReader().use { reader ->
                            reader.lineSequence().forEach { line ->
                                output.appendLine(line)
                                println("MPV: $line")
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                // Give MPV time to attach IPC (Windows GUI builds may fork; IPC confirms real player).
                val ipcReady = waitForIpc(ipcPath, timeoutMs = 8000)
                if (!ipcReady && !process.isAlive) {
                    val tail = output.toString().takeLast(4000)
                    logFile.appendText("IPC not ready; process alive=${process.isAlive}\n$tail\n")
                    return@withContext Result.failure(
                        RuntimeException(
                            "MPV exited immediately. Missing headers or invalid stream? See ${logFile.absolutePath}"
                        )
                    )
                }

                GlobalScope.launch(Dispatchers.IO) {
                    trackPlayback(process, ipcPath, latest, logFile, output)
                }

                Result.success(Unit)
            } catch (e: Exception) {
                println("MPV launch failed: ${e.message}")
                e.printStackTrace()
                Result.failure(e)
            }
        }

    private fun resolveMpvExecutable(isWindows: Boolean): File? {
        val names = if (isWindows) listOf("mpv.com", "mpv.exe") else listOf("mpv")
        val candidates = listOf(
            File("mpv"),
            File("desktopApp/mpv"),
            File("desktop-app/mpv"),
            // Common Homebrew locations on macOS
            File("/opt/homebrew/bin"),
            File("/usr/local/bin"),
            File("/usr/bin"),
        )
        for (base in candidates) {
            for (name in names) {
                val f = File(base, name)
                if (f.isFile && f.canExecute()) return f.absoluteFile
            }
        }
        // Fall back to PATH lookup
        return try {
            val which = if (isWindows) "where" else "which"
            val proc = ProcessBuilder(which, "mpv").redirectErrorStream(true).start()
            val path = proc.inputStream.bufferedReader().readLine()?.trim()
            proc.waitFor(3, TimeUnit.SECONDS)
            if (!path.isNullOrBlank()) {
                val f = File(path)
                if (f.isFile) f.absoluteFile else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun waitForIpc(ipcPath: String, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (tryIpcCommand(ipcPath, """{"command":["get_property","playback-time"]}""")) {
                return true
            }
            Thread.sleep(200)
        }
        return tryIpcCommand(ipcPath, """{"command":["get_property","filename"]}""")
    }

    private fun tryIpcCommand(ipcPath: String, json: String): Boolean {
        return ipcRequest(ipcPath, json) != null
    }

    private fun ipcRequest(ipcPath: String, json: String): String? {
        return try {
            if (PlatformPaths.currentOS == PlatformPaths.OS.WINDOWS) {
                RandomAccessFile(ipcPath, "rw").use { pipe ->
                    pipe.write((json + "\n").toByteArray(Charsets.UTF_8))
                    val buffer = ByteArray(8192)
                    val read = pipe.read(buffer)
                    if (read > 0) String(buffer, 0, read, Charsets.UTF_8) else null
                }
            } else {
                // macOS / Linux: mpv --input-ipc-server uses a Unix domain socket
                val address = UnixDomainSocketAddress.of(ipcPath)
                SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                    channel.connect(address)
                    val payload = (json + "\n").toByteArray(StandardCharsets.UTF_8)
                    channel.write(ByteBuffer.wrap(payload))
                    val buffer = ByteBuffer.allocate(8192)
                    val read = channel.read(buffer)
                    if (read > 0) {
                        buffer.flip()
                        StandardCharsets.UTF_8.decode(buffer).toString()
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun ipcGetProperty(ipcPath: String, property: String): Double? {
        val line = ipcRequest(ipcPath, """{"command":["get_property","$property"]}""") ?: return null
        val regex = Regex(""""data"\s*:\s*([0-9.]+)""")
        return regex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private suspend fun trackPlayback(
        process: Process,
        ipcPath: String,
        history: WatchHistory,
        logFile: File,
        output: StringBuilder
    ) {
        try {
            var lastPos = history.position
            var duration = history.duration

            while (process.isAlive) {
                val pos = ipcGetProperty(ipcPath, "time-pos")
                val dur = ipcGetProperty(ipcPath, "duration")
                if (pos != null && pos.isFinite() && pos >= 0) {
                    lastPos = pos.toLong()
                }
                if (dur != null && dur.isFinite() && dur > 0) {
                    duration = dur.toLong()
                }
                Thread.sleep(2000)
            }

            process.waitFor(5, TimeUnit.SECONDS)

            logFile.appendText(
                buildString {
                    appendLine("--- EXIT ${process.exitValue()} ---")
                    appendLine("Final position: $lastPos / $duration")
                    if (output.isNotEmpty()) appendLine(output.toString().takeLast(8000))
                    appendLine()
                }
            )

            if (duration >= PlayerLinkHandler.MIN_DURATION_TO_SAVE_SECONDS && lastPos > 0) {
                DesktopDataStore.setLastWatched(
                    history.copy(position = lastPos, duration = duration)
                )
                println("Saved watch progress: $lastPos / $duration s")
            }
        } catch (e: Exception) {
            println("MPV progress tracking failed: ${e.message}")
        }
    }
}
