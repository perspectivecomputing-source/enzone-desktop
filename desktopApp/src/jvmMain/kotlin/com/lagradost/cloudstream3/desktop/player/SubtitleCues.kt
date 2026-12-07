package com.lagradost.cloudstream3.desktop.player

/**
 * Timed caption cues drawn by the player. LibVLC's callback video surface copies
 * the picture before subpictures are blended, so a selected track never appears
 * in the frame itself.
 */
data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

object SubtitleCues {
    fun parse(raw: String): List<SubtitleCue> {
        if (raw.indexOf('\u0000') >= 0) return emptyList()
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val trimmed = text.trimStart()
        val cues = when {
            trimmed.startsWith("WEBVTT") -> parseTimedBlocks(text)
            trimmed.contains("Dialogue:") && trimmed.contains("[Script Info]", ignoreCase = true) ||
                trimmed.contains("Format:") && trimmed.contains("Dialogue:") -> parseAss(text)
            else -> parseTimedBlocks(text)
        }
        return cues.sortedBy { it.startMs }
    }

    fun textAt(cues: List<SubtitleCue>, timeMs: Long): String? {
        if (cues.isEmpty() || timeMs < 0) return null
        val lines = cues.filter { timeMs >= it.startMs && timeMs < it.endMs }.map { it.text }
        if (lines.isEmpty()) return null
        return lines.joinToString("\n")
    }

    private fun parseTimedBlocks(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (block in text.split(Regex("\n\\s*\n"))) {
            val lines = block.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
            if (lines.isEmpty()) continue
            val head = lines.first().trim()
            if (head == "WEBVTT" || head.startsWith("NOTE") || head.startsWith("STYLE") || head.startsWith("REGION")) {
                continue
            }
            val timingIndex = lines.indexOfFirst { it.contains("-->") }
            if (timingIndex < 0) continue
            val timing = lines[timingIndex]
            val start = parseTimestamp(timing.substringBefore("-->")) ?: continue
            val end = parseTimestamp(timing.substringAfter("-->").trim().substringBefore(" ")) ?: continue
            if (end <= start) continue
            val body = cleanText(lines.drop(timingIndex + 1).joinToString("\n"))
            if (body.isNotEmpty()) cues += SubtitleCue(start, end, body)
        }
        return cues
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (line in text.lineSequence()) {
            if (!line.startsWith("Dialogue:")) continue
            val parts = line.substringAfter(':').trim().split(',', limit = 10)
            if (parts.size < 10) continue
            val start = parseAssTimestamp(parts[1]) ?: continue
            val end = parseAssTimestamp(parts[2]) ?: continue
            if (end <= start) continue
            val body = cleanText(
                parts[9]
                    .replace("\\N", "\n", ignoreCase = true)
                    .replace("\\n", "\n")
                    .replace("\\h", " ", ignoreCase = true)
                    .replace(Regex("\\{[^}]*}"), "")
            )
            if (body.isNotEmpty()) cues += SubtitleCue(start, end, body)
        }
        return cues
    }

    private fun parseTimestamp(raw: String): Long? {
        val match = TIMESTAMP.find(raw.trim()) ?: return null
        val hour = match.groupValues[1].toLongOrNull() ?: 0L
        val minute = match.groupValues[2].toLongOrNull() ?: return null
        val second = match.groupValues[3].toLongOrNull() ?: return null
        val fraction = match.groupValues[4]
        val millis = when (fraction.length) {
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.take(3).toLong()
        }
        return ((hour * 60 + minute) * 60 + second) * 1000 + millis
    }

    private fun parseAssTimestamp(raw: String): Long? {
        val match = ASS_TIMESTAMP.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toLong()
        val minute = match.groupValues[2].toLong()
        val second = match.groupValues[3].toLong()
        val centi = match.groupValues[4].toLong()
        return ((hour * 60 + minute) * 60 + second) * 1000 + centi * 10
    }

    private fun cleanText(raw: String): String {
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</?[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
    }

    private val TIMESTAMP = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
    private val ASS_TIMESTAMP = Regex("""(\d+):(\d{2}):(\d{2})\.(\d{2})""")
}
