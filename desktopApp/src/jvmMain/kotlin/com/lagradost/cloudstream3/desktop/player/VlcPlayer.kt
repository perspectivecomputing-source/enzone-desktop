package com.lagradost.cloudstream3.desktop.player

import com.lagradost.cloudstream3.desktop.storage.DesktopDataStore
import com.lagradost.cloudstream3.desktop.storage.WatchHistory
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object VlcPlayer {

    suspend fun play(link: ExtractorLink, subtitles: List<String>, history: WatchHistory): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val validated = PlayerLinkHandler.validate(link).getOrElse {
                    return@withContext Result.failure(it)
                }

                val vlcExecutable = findVlcExecutable()
                    ?: return@withContext Result.failure(
                        IllegalStateException("VLC not found. Install VLC or use MPV.")
                    )

                val latest = DesktopDataStore.getLastWatched(history.parentId) ?: history
                val startSec = PlayerLinkHandler.resumeStartSeconds(latest.position, latest.duration)

                val args = mutableListOf(vlcExecutable)
                val headerBlock = PlayerLinkHandler.buildVlcExtraHeaders(validated.headers)
                if (headerBlock.isNotBlank()) {
                    args.add("--http-extra-headers=$headerBlock")
                }

                subtitles.filter { it.isNotBlank() }.forEach { sub ->
                    args.add("--sub-file=$sub")
                }

                if (startSec > 0) {
                    args.add("--start-time=$startSec")
                }

                if (validated.useUrlFile) {
                    val listFile = PlayerLinkHandler.writeUrlListFile(
                        "cloudstream_vlc_url_",
                        validated.displayTitle,
                        validated.url
                    )
                    args.add(listFile.absolutePath)
                } else {
                    args.add(validated.url)
                }

                println("Launching VLC (${validated.streamKind}): ${validated.displayTitle}")

                val process = ProcessBuilder(args)
                    .redirectErrorStream(true)
                    .start()

                GlobalScope.launch(Dispatchers.IO) {
                    try {
                        process.inputStream.bufferedReader().use { reader ->
                            reader.lineSequence().forEach { println("VLC: $it") }
                        }
                        process.waitFor()
                    } catch (e: Exception) {
                        println("VLC process ended: ${e.message}")
                    }
                }

                Result.success(Unit)
            } catch (e: Exception) {
                println("VLC launch failed: ${e.message}")
                Result.failure(e)
            }
        }

    private fun findVlcExecutable(): String? {
        try {
            fun probeCommand(vararg cmd: String): String? {
                return try {
                    val process = ProcessBuilder(cmd.toList())
                        .redirectErrorStream(true)
                        .start()
                    process.inputStream.bufferedReader().use { it.readLine()?.trim()?.takeIf { it.isNotBlank() } }
                } catch (_: Exception) {
                    null
                }
            }

            val os = System.getProperty("os.name").lowercase()
            if (os.contains("win")) {
                probeCommand("where", "vlc")?.let { return it }
                val bases = listOfNotNull(
                    System.getenv("ProgramFiles"),
                    System.getenv("ProgramFiles(x86)"),
                    System.getenv("ProgramW6432")
                )
                for (base in bases) {
                    val p = File(base, "VideoLAN\\VLC\\vlc.exe")
                    if (p.exists()) return p.absolutePath
                }
            } else {
                probeCommand("which", "vlc")?.let { return it }
                listOf(
                    "/Applications/VLC.app/Contents/MacOS/VLC",
                    "/usr/local/bin/vlc",
                    "/opt/homebrew/bin/vlc"
                ).forEach { if (File(it).exists()) return it }
            }
        } catch (_: Exception) {
        }
        return null
    }
}
