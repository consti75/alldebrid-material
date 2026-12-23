package de.alldebrid.material.util

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object Formatters {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val MAGNET_REGEX = Regex("""magnet:\?[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val INFOHASH_REGEX = Regex("""^[0-9a-fA-F]{40}$|^[A-Za-z2-7]{32}$""")

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "flv", "wmv", "3gp", "ogv", "m3u8"
    )
    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "aac", "ogg", "opus", "m4a", "wav", "wma"
    )

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val unit = 1024.0
        if (bytes < unit) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceAtMost(5)
        val prefix = "KMGTPE"[exp - 1]
        val value = bytes / unit.pow(exp.toDouble())
        return String.format(Locale.getDefault(), "%.2f %sB", value, prefix)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatMegabytes(mb: Long): String {
        return if (mb >= 1024L) {
            String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
        } else {
            "$mb MB"
        }
    }

    fun formatUnixDate(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return "—"
        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        return df.format(Date(epochSeconds * 1000L))
    }

    fun formatUnixDateOnly(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return "—"
        val df = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
        return df.format(Date(epochSeconds * 1000L))
    }

    fun extractHttpLinks(text: String): List<String> {
        return URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ';', ')') }.distinct().toList()
    }

    fun extractMagnets(text: String): List<String> {
        val found = MAGNET_REGEX.findAll(text).map { it.value }.toMutableList()
        text.lines().map { it.trim() }.filter { INFOHASH_REGEX.matches(it) }.forEach { found.add(it) }
        return found.distinct()
    }

    fun isLikelyMediaFile(filename: String): Boolean {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in VIDEO_EXTENSIONS || ext in AUDIO_EXTENSIONS
    }

    fun isLikelyAudioFile(filename: String): Boolean {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in AUDIO_EXTENSIONS
    }

    fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
        return cleaned.ifEmpty { "alldebrid_download" }
    }
}
