package de.alldebrid.material.data.local

import android.content.Context
import de.alldebrid.material.data.model.MagnetStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class FavoriteMagnet(
    val id: Long,
    val filename: String,
    val size: Long,
    val savedAt: Long
) {
    fun toMagnetStatus(): MagnetStatus = MagnetStatus(
        id = id,
        filename = filename,
        size = size,
        status = "Ready",
        statusCode = 4,
        downloaded = size,
        uploaded = 0L,
        seeders = 0,
        downloadSpeed = 0L,
        uploadSpeed = 0L,
        uploadDate = savedAt / 1000L,
        completionDate = savedAt / 1000L
    )
}

/**
 * App-exclusive local storage for favoriting complete Magnets/Torrents
 * (not supported on the AllDebrid website itself).
 */
class FavoriteMagnetsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _favorites = MutableStateFlow(loadAll())
    val favorites: StateFlow<List<FavoriteMagnet>> = _favorites.asStateFlow()

    fun isFavorite(magnetId: Long): Boolean = _favorites.value.any { it.id == magnetId }

    fun toggle(magnet: MagnetStatus): Boolean {
        val current = _favorites.value.toMutableList()
        val idx = current.indexOfFirst { it.id == magnet.id }
        val nowFavorite = if (idx >= 0) {
            current.removeAt(idx)
            false
        } else {
            current.add(
                0,
                FavoriteMagnet(
                    id = magnet.id,
                    filename = magnet.filename.ifBlank { "#${magnet.id}" },
                    size = magnet.size,
                    savedAt = System.currentTimeMillis()
                )
            )
            true
        }
        persist(current)
        _favorites.value = current
        return nowFavorite
    }

    fun remove(magnetId: Long) {
        val updated = _favorites.value.filterNot { it.id == magnetId }
        persist(updated)
        _favorites.value = updated
    }

    private fun loadAll(): List<FavoriteMagnet> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optLong("id", 0L)
                if (id <= 0L) return@mapNotNull null
                FavoriteMagnet(
                    id = id,
                    filename = obj.optString("filename", "#$id"),
                    size = obj.optLong("size", 0L),
                    savedAt = obj.optLong("savedAt", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<FavoriteMagnet>) {
        val arr = JSONArray()
        list.forEach { fav ->
            arr.put(
                JSONObject().apply {
                    put("id", fav.id)
                    put("filename", fav.filename)
                    put("size", fav.size)
                    put("savedAt", fav.savedAt)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "alldebrid_favorite_magnets"
        private const val KEY_ITEMS = "favorite_magnets_json"

        @Volatile
        private var instance: FavoriteMagnetsStore? = null

        fun get(context: Context): FavoriteMagnetsStore = instance ?: synchronized(this) {
            instance ?: FavoriteMagnetsStore(context.applicationContext).also { instance = it }
        }
    }
}
