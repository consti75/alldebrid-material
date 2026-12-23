package de.alldebrid.material.data.local

import android.content.Context
import org.json.JSONObject
import java.util.Locale

data class SavedPlaybackPosition(
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Remembers playback positions per media title/filename so the player can offer
 * "Resume from MM:SS" even when AllDebrid generates a fresh direct URL on each unlock.
 */
class PlaybackProgressStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPosition(titleOrName: String): SavedPlaybackPosition? {
        val key = normalizeKey(titleOrName) ?: return null
        val raw = prefs.getString(key, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val pos = obj.optLong("pos", 0L)
            val dur = obj.optLong("dur", 0L)
            val ts = obj.optLong("ts", 0L)
            if (pos >= MIN_RESUME_MS) SavedPlaybackPosition(pos, dur, ts) else null
        }.getOrNull()
    }

    fun savePosition(titleOrName: String, positionMs: Long, durationMs: Long) {
        val key = normalizeKey(titleOrName) ?: return
        if (durationMs <= 0L) return

        val remainingMs = durationMs - positionMs
        val fraction = positionMs.toFloat() / durationMs.toFloat()

        // If user barely started (< 15s) or finished (>= 95% or < 30s left), clear saved progress
        if (positionMs < MIN_RESUME_MS || fraction >= FINISHED_FRACTION || remainingMs <= FINISHED_REMAINING_MS) {
            if (prefs.contains(key)) {
                prefs.edit().remove(key).apply()
            }
            return
        }

        val payload = JSONObject().apply {
            put("pos", positionMs)
            put("dur", durationMs)
            put("ts", System.currentTimeMillis())
        }.toString()

        prefs.edit().putString(key, payload).apply()
        pruneIfNeeded()
    }

    fun clearPosition(titleOrName: String) {
        val key = normalizeKey(titleOrName) ?: return
        prefs.edit().remove(key).apply()
    }

    private fun pruneIfNeeded() {
        val all = prefs.all
        if (all.size <= MAX_ENTRIES) return
        val sortedKeys = all.entries.mapNotNull { (k, v) ->
            val ts = runCatching { JSONObject(v as String).optLong("ts", 0L) }.getOrDefault(0L)
            k to ts
        }.sortedByDescending { it.second }

        val toRemove = sortedKeys.drop(MAX_ENTRIES).map { it.first }
        if (toRemove.isNotEmpty()) {
            val editor = prefs.edit()
            toRemove.forEach { editor.remove(it) }
            editor.apply()
        }
    }

    private fun normalizeKey(raw: String): String? {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return null
        return "p:$cleaned"
    }

    companion object {
        private const val PREFS_NAME = "alldebrid_playback_progress"
        private const val MIN_RESUME_MS = 15_000L
        private const val FINISHED_REMAINING_MS = 30_000L
        private const val FINISHED_FRACTION = 0.95f
        private const val MAX_ENTRIES = 250

        @Volatile
        private var instance: PlaybackProgressStore? = null

        fun get(context: Context): PlaybackProgressStore = instance ?: synchronized(this) {
            instance ?: PlaybackProgressStore(context.applicationContext).also { instance = it }
        }
    }
}
