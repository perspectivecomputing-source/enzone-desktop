package com.lagradost.cloudstream3.desktop.player

import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import java.io.File

/**
 * Locates LibVLC for in-app playback (VLC.app / Homebrew / system paths).
 */
object VlcNative {
    @Volatile
    private var discovered = false

    @Synchronized
    fun ensureDiscovered(): Boolean {
        if (discovered) return true
        prependLibraryPaths(candidateLibDirs())
        discovered = NativeDiscovery().discover()
        return discovered
    }

    private fun candidateLibDirs(): List<File> {
        val dirs = mutableListOf<File>()
        when (PlatformPaths.currentOS) {
            PlatformPaths.OS.MACOS -> {
                dirs += File("/Applications/VLC.app/Contents/MacOS/lib")
                dirs += File("/opt/homebrew/lib")
                dirs += File("/usr/local/lib")
            }
            PlatformPaths.OS.WINDOWS -> {
                listOfNotNull(
                    System.getenv("ProgramFiles"),
                    System.getenv("ProgramFiles(x86)"),
                    System.getenv("ProgramW6432")
                ).forEach { base ->
                    dirs += File(base, "VideoLAN/VLC")
                }
            }
            PlatformPaths.OS.LINUX -> {
                dirs += File("/usr/lib")
                dirs += File("/usr/local/lib")
                dirs += File("/usr/lib/x86_64-linux-gnu")
            }
            else -> Unit
        }
        return dirs.filter { it.isDirectory }
    }

    private fun prependLibraryPaths(dirs: List<File>) {
        if (dirs.isEmpty()) return
        val addition = dirs.joinToString(File.pathSeparator) { it.absolutePath }
        val existing = System.getProperty("jna.library.path")
        System.setProperty(
            "jna.library.path",
            if (existing.isNullOrBlank()) addition else "$addition${File.pathSeparator}$existing"
        )
        // VLC plugin path (macOS app bundle)
        val plugins = File("/Applications/VLC.app/Contents/MacOS/plugins")
        if (plugins.isDirectory && System.getenv("VLC_PLUGIN_PATH").isNullOrBlank()) {
            try {
                // Best-effort; may be ignored depending on OS security.
                System.setProperty("VLC_PLUGIN_PATH", plugins.absolutePath)
            } catch (_: Throwable) {
            }
        }
    }
}
