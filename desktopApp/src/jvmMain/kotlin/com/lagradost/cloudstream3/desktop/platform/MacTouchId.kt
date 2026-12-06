package com.lagradost.cloudstream3.desktop.platform

import com.lagradost.cloudstream3.desktop.profile.TouchIdGate
import com.lagradost.cloudstream3.desktop.profile.TouchIdOutcome
import com.lagradost.cloudstream3.desktop.profile.TouchIdOutcomes
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Touch ID for profile unlock. Runs a tiny signed helper so LocalAuthentication
 * has its own run loop — calling it through JNA from the Compose window has
 * crashed this app before.
 *
 * Success means an enrolled finger for this Mac user matched. It does not
 * check the profile PIN.
 */
object MacTouchId : TouchIdGate {
    private val running = AtomicReference<Process?>(null)
    private val cancelled = AtomicBoolean(false)

    override fun available(): Boolean = run(listOf("probe"), PROBE_TIMEOUT_SECONDS).first == 0

    override fun authenticate(reason: String): TouchIdOutcome {
        cancelled.set(false)
        val safeReason = reason.replace(Regex("[\\r\\n]+"), " ").take(MAX_REASON)
        val (code, detail) = run(listOf("prompt", safeReason), PROMPT_TIMEOUT_SECONDS)
        if (code == 0) return TouchIdOutcome.Success
        if (cancelled.get()) return TouchIdOutcome.Cancelled
        return TouchIdOutcomes.fromExit(code, detail)
    }

    override fun cancel() {
        cancelled.set(true)
        running.getAndSet(null)?.destroyForcibly()
    }

    private fun run(args: List<String>, timeoutSeconds: Long): Pair<Int, String> {
        val binary = helperBinary() ?: return UNAVAILABLE to "Touch ID isn't available"
        if (cancelled.get() && args.firstOrNull() == "prompt") return CANCELLED to ""
        return try {
            val process = ProcessBuilder(listOf(binary.absolutePath) + args).start()
            if (cancelled.get() && args.firstOrNull() == "prompt") {
                process.destroyForcibly()
                return CANCELLED to ""
            }
            running.set(process)
            if (cancelled.get() && args.firstOrNull() == "prompt") process.destroyForcibly()
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                process.waitFor(2, TimeUnit.SECONDS)
            }
            val detail = process.errorStream.bufferedReader().use { it.readText() }.trim()
            val code = if (finished) process.exitValue() else CANCELLED
            code to detail
        } catch (_: Exception) {
            UNAVAILABLE to "Touch ID isn't available"
        } finally {
            running.set(null)
        }
    }

    private fun helperBinary(): File? {
        val relative = "EnzoneTouchId.app/Contents/MacOS/EnzoneTouchId"
        val resources = System.getProperty("compose.application.resources.dir")
        val cwd = File(System.getProperty("user.dir"))
        val candidates = listOfNotNull(
            resources?.let { File(it, relative) },
            cwd.resolve("build/app-resources/macos/$relative"),
            cwd.resolve("desktopApp/build/app-resources/macos/$relative"),
        )
        return candidates.firstOrNull { it.isFile && it.canExecute() }
    }

    private const val UNAVAILABLE = 2
    private const val CANCELLED = 3
    private const val PROBE_TIMEOUT_SECONDS = 5L
    private const val PROMPT_TIMEOUT_SECONDS = 180L
    private const val MAX_REASON = 80
}
