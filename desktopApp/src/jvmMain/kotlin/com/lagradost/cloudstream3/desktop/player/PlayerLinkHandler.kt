package com.lagradost.cloudstream3.desktop.player

import com.lagradost.cloudstream3.utils.ExtractorLink

/**
 * Validates an ExtractorLink and normalizes its headers for in-app LibVLC playback.
 * Mirrors Android CS3IPlayer header handling: referer + custom headers on every request.
 */
object PlayerLinkHandler {

    const val MIN_DURATION_TO_SAVE_SECONDS = 30L
    const val RESUME_RESET_PERCENT = 95L
    const val RESUME_MIN_PERCENT = 1L

    data class ValidatedLink(
        val url: String,
        val displayTitle: String,
        val headers: Map<String, String>,
    )

    fun validate(link: ExtractorLink): Result<ValidatedLink> {
        val url = link.url.trim()
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("Stream URL is empty."))
        }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Unsupported stream URL scheme: ${url.take(12)}..."))
        }

        val headers = buildHeaderMap(link)
        if (headers.values.any { it.isBlank() && it != "" }) {
            return Result.failure(IllegalArgumentException("Stream headers contain invalid empty values."))
        }

        return Result.success(
            ValidatedLink(
                url = url,
                displayTitle = sanitizeDisplayTitle(link.name),
                headers = headers,
            )
        )
    }

    fun buildHeaderMap(link: ExtractorLink): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        link.getAllHeaders().forEach { (key, value) ->
            val cleaned = value.replace("\r", "").replace("\n", "").trim()
            if (key.isNotBlank() && cleaned.isNotEmpty()) {
                merged[key] = cleaned
            }
        }
        // No default User-Agent is injected; extensions that need one supply it in link.headers.
        // A forged browser User-Agent triggers Cloudflare JS challenges (HTTP 403).
        return merged
    }

    fun sanitizeDisplayTitle(raw: String): String {
        return raw
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(",", " ")
            .trim()
            .take(120)
            .ifBlank { "CloudStream" }
    }

    /**
     * Resume position in seconds, or 0 to start from the beginning.
     * Aligns with Android [getPos]: skip if >=95% watched, near-zero, or duration too short.
     */
    fun resumeStartSeconds(position: Long, duration: Long): Long {
        if (position <= 0) return 0
        if (duration < MIN_DURATION_TO_SAVE_SECONDS) return 0
        val percent = position * 100 / duration
        if (percent >= RESUME_RESET_PERCENT) return 0
        if (percent <= RESUME_MIN_PERCENT) return 0
        return position.coerceAtLeast(0)
    }
}
