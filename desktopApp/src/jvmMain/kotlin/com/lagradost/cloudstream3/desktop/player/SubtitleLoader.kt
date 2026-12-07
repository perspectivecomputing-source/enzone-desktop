package com.lagradost.cloudstream3.desktop.player

import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/** Downloads an external caption file and turns it into cues the player can draw. */
object SubtitleLoader {
    private const val MAX_BYTES = 2_000_000

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun load(url: String, headers: Map<String, String>): List<SubtitleCue> {
        val body = read(url, headers) ?: return emptyList()
        return SubtitleCues.parse(body)
    }

    private fun read(url: String, headers: Map<String, String>): String? {
        if (url.startsWith("file:")) {
            return runCatching { File(URI(url)).readText() }.getOrNull()
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val request = Request.Builder().url(url).applyHeaders(headers).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bytes = response.body?.bytes() ?: return null
            if (bytes.size > MAX_BYTES) return null
            val charset = response.body?.contentType()?.charset() ?: Charsets.UTF_8
            return String(bytes, charset)
        }
    }

    private fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder {
        var hasUserAgent = false
        headers.forEach { (key, value) ->
            if (key.isBlank() || value.isBlank()) return@forEach
            if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
            runCatching { header(key, value) }
        }
        if (!hasUserAgent) {
            header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
        }
        return this
    }
}
