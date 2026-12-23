package de.alldebrid.material.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(
        val code: String,
        val message: String,
        val verifToken: String? = null
    ) : ApiResult<Nothing>
}

@Serializable
data class ApiErrorPayload(
    val code: String = "UNKNOWN_ERROR",
    val message: String = "Unknown error",
    val token: String? = null
)

// --- Auth & PIN ---

data class PinData(
    val pin: String,
    val check: String,
    val expiresIn: Int,
    val userUrl: String,
    val baseUrl: String
)

data class PinCheckData(
    val activated: Boolean,
    val expiresIn: Int,
    val apiKey: String?
)

data class VerifStatusData(
    val verif: String, // "waiting", "allowed", "denied"
    val resendable: Boolean,
    val apiKey: String?
)

// --- User ---

data class UserInfo(
    val username: String,
    val email: String,
    val isPremium: Boolean,
    val isSubscribed: Boolean,
    val isTrial: Boolean,
    val premiumUntil: Long,
    val lang: String,
    val preferredDomain: String,
    val fidelityPoints: Int,
    val limitedHostersQuotas: Map<String, Long>,
    val remainingTrialQuota: Long?,
    val notifications: List<String>
)

// --- Links ---

data class LinkInfoItem(
    val link: String,
    val filename: String?,
    val size: Long?,
    val host: String?,
    val hostDomain: String?,
    val errorCode: String? = null,
    val errorMessage: String? = null
)

data class StreamQuality(
    val id: String,
    val ext: String,
    val quality: String,
    val filesize: Long,
    val proto: String,
    val name: String,
    val audioBitrate: Int? = null
)

data class UnlockedLink(
    val originalLink: String,
    val link: String,
    val host: String,
    val hostDomain: String,
    val filename: String,
    val filesize: Long,
    val id: String,
    val delayedId: Int? = null,
    val streams: List<StreamQuality> = emptyList()
)

data class StreamingLinkResult(
    val link: String?,
    val filename: String,
    val filesize: Long,
    val delayedId: Int?
)

data class DelayedLinkResult(
    val status: Int, // 1 = processing, 2 = ready, 3 = error
    val timeLeft: Int,
    val link: String?
)

// --- Magnets ---

data class MagnetUploadResult(
    val input: String,
    val name: String?,
    val hash: String?,
    val size: Long,
    val ready: Boolean,
    val id: Long?,
    val errorCode: String? = null,
    val errorMessage: String? = null
)

data class MagnetStatus(
    val id: Long,
    val filename: String,
    val size: Long,
    val status: String,
    val statusCode: Int,
    val downloaded: Long,
    val uploaded: Long,
    val seeders: Int,
    val downloadSpeed: Long,
    val uploadSpeed: Long,
    val uploadDate: Long,
    val completionDate: Long,
    val files: List<MagnetFileNode> = emptyList()
) {
    val isReady: Boolean get() = statusCode == 4
    val isProcessing: Boolean get() = statusCode in 0..3
    val isError: Boolean get() = statusCode >= 5
    val progress: Float
        get() = when {
            isReady -> 1f
            size > 0 -> (downloaded.toFloat() / size.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class MagnetFileNode(
    val name: String,
    val size: Long = 0L,
    val link: String? = null,
    val children: List<MagnetFileNode> = emptyList()
) {
    val isFolder: Boolean get() = link == null && children.isNotEmpty()
    fun totalFilesCount(): Int = if (link != null) 1 else children.sumOf { it.totalFilesCount() }
    fun totalSize(): Long = if (link != null) size else children.sumOf { it.totalSize() }
    fun flattenFiles(prefix: String = ""): List<FlattenedMagnetFile> {
        val currentPath = if (prefix.isEmpty()) name else "$prefix / $name"
        return if (link != null) {
            listOf(FlattenedMagnetFile(name = name, path = currentPath, size = size, link = link))
        } else {
            children.flatMap { it.flattenFiles(currentPath) }
        }
    }
}

data class FlattenedMagnetFile(
    val name: String,
    val path: String,
    val size: Long,
    val link: String
)

// --- Hosts ---

enum class HostCategory { HOST, STREAM, REDIRECTOR }

data class HostServiceInfo(
    val key: String,
    val name: String,
    val type: String, // "premium" or "free"
    val category: HostCategory,
    val domains: List<String>,
    val status: Boolean?,
    val priority: Int? = null,
    val quota: Long? = null,
    val quotaMax: Long? = null,
    val quotaType: String? = null, // "traffic" (MB) or "nb_download"
    val limitSimuDl: Int? = null
)

data class HostsBundle(
    val hosts: List<HostServiceInfo>,
    val streams: List<HostServiceInfo>,
    val redirectors: List<HostServiceInfo>
)

// --- User Saved Links & History ---

data class UserLinkItem(
    val link: String,
    val filename: String,
    val size: Long,
    val date: Long,
    val host: String
)

// --- Resilient JSON Parsing Helpers (handles PHP empty array [] vs {} and int/string variance) ---

internal fun JsonObject.str(key: String, default: String = ""): String =
    (this[key] as? JsonPrimitive)?.contentOrNull ?: default

internal fun JsonObject.strOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

internal fun JsonObject.bool(key: String, default: Boolean = false): Boolean {
    val prim = this[key] as? JsonPrimitive ?: return default
    return prim.booleanOrNull ?: when (prim.contentOrNull?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> default
    }
}

internal fun JsonObject.boolOrNull(key: String): Boolean? {
    val prim = this[key] as? JsonPrimitive ?: return null
    return prim.booleanOrNull ?: when (prim.contentOrNull?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
}

internal fun JsonObject.int(key: String, default: Int = 0): Int {
    val prim = this[key] as? JsonPrimitive ?: return default
    return prim.intOrNull ?: prim.contentOrNull?.toIntOrNull() ?: prim.doubleOrNull?.toInt() ?: default
}

internal fun JsonObject.intOrNull(key: String): Int? {
    val prim = this[key] as? JsonPrimitive ?: return null
    return prim.intOrNull ?: prim.contentOrNull?.toIntOrNull() ?: prim.doubleOrNull?.toInt()
}

internal fun JsonObject.long(key: String, default: Long = 0L): Long {
    val prim = this[key] as? JsonPrimitive ?: return default
    return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull() ?: prim.doubleOrNull?.toLong() ?: default
}

internal fun JsonObject.longOrNull(key: String): Long? {
    val prim = this[key] as? JsonPrimitive ?: return null
    return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull() ?: prim.doubleOrNull?.toLong()
}

internal fun JsonObject.objOrNull(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arrOrEmpty(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

internal fun JsonElement?.asJsonObjectList(): List<JsonObject> = when (this) {
    is JsonArray -> this.mapNotNull { it as? JsonObject }
    is JsonObject -> listOf(this)
    else -> emptyList()
}

internal fun parseMagnetFileNodes(array: JsonArray): List<MagnetFileNode> {
    return array.mapNotNull { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val name = obj.str("n")
        val size = obj.long("s", 0L)
        val link = obj.strOrNull("l")
        val entries = obj["e"] as? JsonArray
        val children = if (entries != null) parseMagnetFileNodes(entries) else emptyList()
        MagnetFileNode(
            name = name,
            size = size,
            link = link,
            children = children
        )
    }
}
