@file:OptIn(com.lagradost.cloudstream3.Prerelease::class, com.lagradost.cloudstream3.UnsafeSSL::class)
package com.lagradost.cloudstream3.desktop

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugServer
import com.lagradost.cloudstream3.desktop.platform.PlatformPaths
import com.lagradost.cloudstream3.desktop.profile.Profiles
import com.lagradost.cloudstream3.desktop.repo.DesktopRepositoryManager
import com.lagradost.cloudstream3.desktop.ui.ApplySeamlessWindowChrome
import com.lagradost.cloudstream3.desktop.ui.CloudstreamApp
import com.lagradost.cloudstream3.desktop.ui.DesktopFullscreen
import com.lagradost.cloudstream3.desktop.ui.DesktopWindowController
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lagradost.cloudstream3.desktop.backup.Backups
import com.lagradost.cloudstream3.desktop.ui.backup.RestorePromptScreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.metaproviders.CrossTmdbProvider
import com.lagradost.cloudstream3.metaproviders.TmdbProvider
import com.lagradost.cloudstream3.metaproviders.TraktProvider
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.insecureApp
import com.lagradost.nicehttp.ignoreAllSSLErrors
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Entry point for Enzone Desktop (macOS / Windows / Linux).
 *
 * Initialization order (matches Android startup semantics):
 *   1. OkHttp global clients (timeouts + HTTP/1.1)
 *   2. Uncaught exception handler
 *   3. BouncyCastle security provider (Android AES-GCM compat)
 *   4. Built-in meta-providers (TMDB, Trakt, CrossTMDB)
 *   5. Load installed plugins (dex2jar conversion)
 *   6. Background auto-updater
 *   7. Profiles
 *   8. Compose UI window
 */
fun main() {
    // Dark native title bar / traffic lights on macOS (must be set before AWT starts).
    if (PlatformPaths.currentOS == PlatformPaths.OS.MACOS) {
        System.setProperty("apple.awt.application.appearance", "system")
        System.setProperty("apple.laf.useScreenMenuBar", "true")
    }
    println("Launching Enzone Desktop...")
    println("Platform: ${PlatformPaths.currentOS}")
    println("App data directory: ${PlatformPaths.appDataDir.absolutePath}")

    DesktopDebugLog.ensureStarted()
    DesktopDebugServer.start()
    // Clear any exclusive fullscreen leftover from a previous crashed session.
    DesktopFullscreen.forceUnlock(null)
    DesktopDebugLog.info(
        "boot",
        "debug UI http://127.0.0.1:${DesktopDebugServer.port} log=${DesktopDebugLog.logFile.absolutePath}"
    )

    // ── 1. Initialize global NiceHttp clients ──────────────────────────
    app.baseClient = okhttp3.OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
        .build()

    insecureApp.baseClient = okhttp3.OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
        .apply {
            try { ignoreAllSSLErrors() } catch (_: Exception) {}
        }
        .build()
    
    // Suppress noisy OkHttp connection pool leak warnings from third-party plugins
    java.util.logging.Logger.getLogger(okhttp3.OkHttpClient::class.java.name).level = java.util.logging.Level.SEVERE
    java.util.logging.Logger.getLogger(okhttp3.internal.platform.Platform::class.java.name).level = java.util.logging.Level.SEVERE

    println("Initialized global NiceHttp clients with 30s timeouts and HTTP/1.1 protocols.")

    // ── 2. Uncaught exception handler ──────────────────────────────────
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        DesktopErrorReporter.report("Unhandled exception in ${thread.name}", throwable)
    }

    // ── 3. BouncyCastle security provider ──────────────────────────────
    java.security.Security.insertProviderAt(org.bouncycastle.jce.provider.BouncyCastleProvider(), 1)
    println("Registered BouncyCastle Security Provider")

    // ── 4. Built-in meta-providers ─────────────────────────────────────
    registerBuiltInProviders()

    // ── 5. Fresh install with a backup in ~/enzone/backup? Ask before anything is created ──
    // Profiles.initialize() would make a blank "Main" profile, after which a restore would be refused,
    // so with an offer pending the rest of startup waits for the user's choice in the window.
    val restoreOffer = Backups.restoreOffer()
    if (restoreOffer == null) completeStartup()

    application {
        val screenSize = java.awt.Toolkit.getDefaultToolkit().screenSize
        val windowWidth = (screenSize.width * 0.7).toInt().dp
        val windowHeight = (screenSize.height * 0.7).toInt().dp
        val state = androidx.compose.ui.window.rememberWindowState(
            width = windowWidth,
            height = windowHeight,
            position = androidx.compose.ui.window.WindowPosition.Aligned(androidx.compose.ui.Alignment.Center)
        )
        DesktopWindowController.attach(state)
        val appIcon = remember {
            runCatching {
                BitmapPainter(useResource("branding/enzone-logo.png") { loadImageBitmap(it) })
            }.getOrNull()
        }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Enzone",
            state = state,
            icon = appIcon,
            // Decorated = real NSWindow traffic lights (close / miniaturize / zoom).
            // Undecorated custom buttons are removed from the sidebar.
            transparent = false,
            undecorated = false,
            resizable = true,
        ) {
            DesktopWindowController.attachWindow(window)
            ApplySeamlessWindowChrome(window)
            var ready by remember { mutableStateOf(restoreOffer == null) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (ready) {
                    CloudstreamApp()
                } else if (restoreOffer != null) {
                    RestorePromptScreen(restoreOffer) {
                        completeStartup()
                        ready = true
                    }
                }
            }
        }
    }
}

/**
 * Everything that needs the user's data in place: profiles (activating one loads its plugins),
 * the plugin updater, re-downloading plugins a restore left missing, and the backup schedule.
 * Runs once, either straight away or after the user answers the restore prompt.
 */
internal fun completeStartup() {
    // ── Profiles: migrate legacy data, then activate. Activation loads that profile's plugins ──
    Profiles.initialize()

    // ── Background auto-updater ────────────────────────────────────────
    if (com.lagradost.cloudstream3.desktop.storage.DesktopSettings.autoUpdatePlugins()) {
        GlobalScope.launch(Dispatchers.IO) {
            try {
                DesktopRepositoryManager.syncAll()
            } catch (e: Exception) {
                println("Startup sync failed: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    // Enabled plugins whose files are missing (after a restore) are downloaded again. A no-op otherwise.
    GlobalScope.launch(Dispatchers.IO) {
        try {
            DesktopRepositoryManager.reinstallMissingPlugins()
        } catch (e: Exception) {
            DesktopDebugLog.warn("boot", "plugin reinstall failed: ${e.message}")
        }
    }

    // Only now: backups must capture migrated, settled data and never a half-started install.
    Backups.start()
}

/**
 * Register the built-in meta-providers that ship with the client.
 */
private fun registerBuiltInProviders() {
    val builtIns = listOf(
        TmdbProvider(),
        TraktProvider(),
        CrossTmdbProvider()
    )
    synchronized(APIHolder.allProviders) {
        builtIns.forEach { provider ->
            provider.sourcePlugin = "built-in"
            APIHolder.allProviders.add(provider)
            APIHolder.addPluginMapping(provider)
        }
    }
    println("Registered ${builtIns.size} built-in meta-providers")
}

