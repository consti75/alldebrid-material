package de.alldebrid.material.data.api

import de.alldebrid.material.BuildConfig
import de.alldebrid.material.data.model.ApiResult
import de.alldebrid.material.data.model.DelayedLinkResult
import de.alldebrid.material.data.model.HostCategory
import de.alldebrid.material.data.model.HostServiceInfo
import de.alldebrid.material.data.model.HostsBundle
import de.alldebrid.material.data.model.LinkInfoItem
import de.alldebrid.material.data.model.MagnetFileNode
import de.alldebrid.material.data.model.MagnetStatus
import de.alldebrid.material.data.model.MagnetUploadResult
import de.alldebrid.material.data.model.PinCheckData
import de.alldebrid.material.data.model.PinData
import de.alldebrid.material.data.model.StreamQuality
import de.alldebrid.material.data.model.StreamingLinkResult
import de.alldebrid.material.data.model.UnlockedLink
import de.alldebrid.material.data.model.UserInfo
import de.alldebrid.material.data.model.UserLinkItem
import de.alldebrid.material.data.model.VerifStatusData
import de.alldebrid.material.data.model.arrOrEmpty
import de.alldebrid.material.data.model.asJsonObjectList
import de.alldebrid.material.data.model.bool
import de.alldebrid.material.data.model.boolOrNull
import de.alldebrid.material.data.model.int
import de.alldebrid.material.data.model.intOrNull
import de.alldebrid.material.data.model.long
import de.alldebrid.material.data.model.longOrNull
import de.alldebrid.material.data.model.objOrNull
import de.alldebrid.material.data.model.parseMagnetFileNodes
import de.alldebrid.material.data.model.str
import de.alldebrid.material.data.model.strOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AllDebridApi(
    private val apiKeyProvider: () -> String?
) {
    private val baseUrl = "https://api.alldebrid.com"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    private suspend fun executeJson(
        request: Request
    ): ApiResult<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val response = client.newCall(request).awaitResponse()
            val bodyString = response.use { it.body?.string().orEmpty() }
            if (bodyString.isBlank()) {
                return@withContext ApiResult.Error(
                    code = "HTTP_${response.code}",
                    message = "Empty response (HTTP ${response.code})"
                )
            }

            val root = runCatching { json.parseToJsonElement(bodyString) as? JsonObject }.getOrNull()
                ?: return@withContext ApiResult.Error(
                    code = "INVALID_JSON",
                    message = "Unexpected response from AllDebrid (HTTP ${response.code})"
                )

            val status = root.str("status")
            if (status == "success") {
                val data = root.objOrNull("data") ?: JsonObject(emptyMap())
                ApiResult.Success(data)
            } else {
                val err = root.objOrNull("error")
                ApiResult.Error(
                    code = err?.str("code", "API_ERROR") ?: "API_ERROR",
                    message = err?.str("message", "Request failed") ?: "Request failed",
                    verifToken = err?.strOrNull("token")
                )
            }
        } catch (e: IOException) {
            ApiResult.Error(
                code = "NETWORK_ERROR",
                message = e.localizedMessage ?: "Network error"
            )
        } catch (e: Exception) {
            ApiResult.Error(
                code = "UNEXPECTED_ERROR",
                message = e.localizedMessage ?: "Unexpected error"
            )
        }
    }

    private fun Request.Builder.addCommonHeaders(authenticated: Boolean, explicitKey: String? = null): Request.Builder {
        header("User-Agent", "AllDebridMaterial/${BuildConfig.VERSION_NAME}")
        header("Accept", "application/json")
        if (authenticated) {
            val key = explicitKey ?: apiKeyProvider()
            if (!key.isNullOrBlank()) {
                header("Authorization", "Bearer $key")
            }
        }
        return this
    }

    private suspend fun get(
        path: String,
        authenticated: Boolean = true,
        explicitKey: String? = null
    ): ApiResult<JsonObject> {
        val request = Request.Builder()
            .url("$baseUrl$path")
            .get()
            .addCommonHeaders(authenticated, explicitKey)
            .build()
        return executeJson(request)
    }

    private suspend fun postForm(
        path: String,
        params: List<Pair<String, String>> = emptyList(),
        authenticated: Boolean = true,
        explicitKey: String? = null
    ): ApiResult<JsonObject> {
        val bodyBuilder = FormBody.Builder()
        params.forEach { (k, v) -> bodyBuilder.add(k, v) }
        val request = Request.Builder()
            .url("$baseUrl$path")
            .post(bodyBuilder.build())
            .addCommonHeaders(authenticated, explicitKey)
            .build()
        return executeJson(request)
    }

    // ==================== PIN AUTH & VERIFICATION ====================

    suspend fun getPin(): ApiResult<PinData> {
        return when (val res = get("/v4.1/pin/get", authenticated = false)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                ApiResult.Success(
                    PinData(
                        pin = d.str("pin"),
                        check = d.str("check"),
                        expiresIn = d.int("expires_in", 600),
                        userUrl = d.str("user_url", "https://alldebrid.com/pin/"),
                        baseUrl = d.str("base_url", "https://alldebrid.com/pin/")
                    )
                )
            }
        }
    }

    suspend fun checkPin(pin: String, check: String): ApiResult<PinCheckData> {
        val res = postForm(
            path = "/v4/pin/check",
            params = listOf("pin" to pin, "check" to check),
            authenticated = false
        )
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                ApiResult.Success(
                    PinCheckData(
                        activated = d.bool("activated", false),
                        expiresIn = d.int("expires_in", 0),
                        apiKey = d.strOrNull("apikey")
                    )
                )
            }
        }
    }

    suspend fun checkEmailVerification(token: String): ApiResult<VerifStatusData> {
        val res = postForm(
            path = "/v4/user/verif",
            params = listOf("token" to token),
            authenticated = false
        )
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                ApiResult.Success(
                    VerifStatusData(
                        verif = d.str("verif", "waiting"),
                        resendable = d.bool("resendable", false),
                        apiKey = d.strOrNull("apikey")
                    )
                )
            }
        }
    }

    suspend fun resendEmailVerification(token: String, explicitKey: String? = null): ApiResult<Boolean> {
        val res = postForm(
            path = "/v4/user/verif/resend",
            params = listOf("token" to token),
            authenticated = true,
            explicitKey = explicitKey
        )
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.bool("sent", true))
        }
    }

    // ==================== USER ====================

    suspend fun getUser(explicitKey: String? = null): ApiResult<UserInfo> {
        return when (val res = get("/v4/user", authenticated = true, explicitKey = explicitKey)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val u = res.data.objOrNull("user")
                    ?: return ApiResult.Error("PARSE_ERROR", "Missing user payload")
                val quotasObj = u.objOrNull("limitedHostersQuotas")
                val quotas = buildMap<String, Long> {
                    quotasObj?.forEach { (k, v) ->
                        val q = (v as? JsonPrimitive)?.longOrNull
                            ?: (v as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
                        if (q != null) put(k, q)
                    }
                }
                val notifs = u.arrOrEmpty("notifications").mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull
                }
                ApiResult.Success(
                    UserInfo(
                        username = u.str("username"),
                        email = u.str("email"),
                        isPremium = u.bool("isPremium"),
                        isSubscribed = u.bool("isSubscribed"),
                        isTrial = u.bool("isTrial"),
                        premiumUntil = u.long("premiumUntil", 0L),
                        lang = u.str("lang", "en"),
                        preferredDomain = u.str("preferedDomain", "com"),
                        fidelityPoints = u.int("fidelityPoints", 0),
                        limitedHostersQuotas = quotas,
                        remainingTrialQuota = u.longOrNull("remainingTrialQuota"),
                        notifications = notifs
                    )
                )
            }
        }
    }

    suspend fun clearNotification(code: String): ApiResult<String> {
        val res = postForm("/v4/user/notification/clear", listOf("code" to code))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Cleared"))
        }
    }

    // ==================== LINKS ====================

    suspend fun getLinkInfos(links: List<String>, password: String? = null): ApiResult<List<LinkInfoItem>> {
        val params = buildList {
            links.forEach { add("link[]" to it) }
            if (!password.isNullOrBlank()) add("password" to password)
        }
        return when (val res = postForm("/v4/link/infos", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val items = res.data.arrOrEmpty("infos").mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val err = obj.objOrNull("error")
                    LinkInfoItem(
                        link = obj.str("link"),
                        filename = obj.strOrNull("filename"),
                        size = obj.longOrNull("size"),
                        host = obj.strOrNull("host"),
                        hostDomain = obj.strOrNull("hostDomain"),
                        errorCode = err?.strOrNull("code"),
                        errorMessage = err?.strOrNull("message")
                    )
                }
                ApiResult.Success(items)
            }
        }
    }

    suspend fun resolveRedirector(link: String): ApiResult<List<String>> {
        val res = postForm("/v4/link/redirector", listOf("link" to link))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val extracted = res.data.arrOrEmpty("links").mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull
                }
                ApiResult.Success(extracted)
            }
        }
    }

    suspend fun unlockLink(link: String, password: String? = null): ApiResult<UnlockedLink> {
        val params = buildList {
            add("link" to link)
            if (!password.isNullOrBlank()) add("password" to password)
        }
        return when (val res = postForm("/v4/link/unlock", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                val streams = d.arrOrEmpty("streams").mapNotNull { elem ->
                    val s = elem as? JsonObject ?: return@mapNotNull null
                    StreamQuality(
                        id = s.str("id"),
                        ext = s.str("ext"),
                        quality = s.str("quality"),
                        filesize = s.long("filesize", 0L),
                        proto = s.str("proto"),
                        name = s.str("name"),
                        audioBitrate = s.intOrNull("abr")
                    )
                }
                ApiResult.Success(
                    UnlockedLink(
                        originalLink = link,
                        link = d.str("link"),
                        host = d.str("host"),
                        hostDomain = d.str("hostDomain"),
                        filename = d.str("filename"),
                        filesize = d.long("filesize", 0L),
                        id = d.str("id"),
                        delayedId = d.intOrNull("delayed"),
                        streams = streams
                    )
                )
            }
        }
    }

    suspend fun getStreamingLink(id: String, streamId: String): ApiResult<StreamingLinkResult> {
        val res = postForm("/v4/link/streaming", listOf("id" to id, "stream" to streamId))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                ApiResult.Success(
                    StreamingLinkResult(
                        link = d.strOrNull("link"),
                        filename = d.str("filename"),
                        filesize = d.long("filesize", 0L),
                        delayedId = d.intOrNull("delayed")
                    )
                )
            }
        }
    }

    suspend fun checkDelayedLink(delayedId: Int): ApiResult<DelayedLinkResult> {
        val res = postForm("/v4/link/delayed", listOf("id" to delayedId.toString()))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val d = res.data
                ApiResult.Success(
                    DelayedLinkResult(
                        status = d.int("status", 1),
                        timeLeft = d.int("time_left", 0),
                        link = d.strOrNull("link")
                    )
                )
            }
        }
    }

    // ==================== MAGNETS ====================

    suspend fun uploadMagnets(magnets: List<String>): ApiResult<List<MagnetUploadResult>> {
        val params = magnets.map { "magnets[]" to it }
        return when (val res = postForm("/v4/magnet/upload", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val items = res.data.arrOrEmpty("magnets").mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val err = obj.objOrNull("error")
                    MagnetUploadResult(
                        input = obj.str("magnet"),
                        name = obj.strOrNull("name"),
                        hash = obj.strOrNull("hash"),
                        size = obj.long("size", 0L),
                        ready = obj.bool("ready", false),
                        id = obj.longOrNull("id"),
                        errorCode = err?.strOrNull("code"),
                        errorMessage = err?.strOrNull("message")
                    )
                }
                ApiResult.Success(items)
            }
        }
    }

    suspend fun uploadTorrentFile(fileName: String, bytes: ByteArray): ApiResult<List<MagnetUploadResult>> {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                name = "files[]",
                filename = fileName,
                body = bytes.toRequestBody("application/x-bittorrent".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url("$baseUrl/v4/magnet/upload/file")
            .post(multipart)
            .addCommonHeaders(authenticated = true)
            .build()

        return when (val res = executeJson(request)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val items = res.data.arrOrEmpty("files").mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val err = obj.objOrNull("error")
                    MagnetUploadResult(
                        input = obj.str("file", fileName),
                        name = obj.strOrNull("name"),
                        hash = obj.strOrNull("hash"),
                        size = obj.long("size", 0L),
                        ready = obj.bool("ready", false),
                        id = obj.longOrNull("id"),
                        errorCode = err?.strOrNull("code"),
                        errorMessage = err?.strOrNull("message")
                    )
                }
                ApiResult.Success(items)
            }
        }
    }

    suspend fun getMagnetStatus(id: Long? = null, statusFilter: String? = null): ApiResult<List<MagnetStatus>> {
        val params = buildList {
            if (id != null) add("id" to id.toString())
            if (!statusFilter.isNullOrBlank()) add("status" to statusFilter)
        }
        return when (val res = postForm("/v4.1/magnet/status", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val list = res.data["magnets"].asJsonObjectList().map { obj ->
                    val filesArr = obj["files"] as? JsonArray
                    MagnetStatus(
                        id = obj.long("id", 0L),
                        filename = obj.str("filename"),
                        size = obj.long("size", 0L),
                        status = obj.str("status"),
                        statusCode = obj.int("statusCode", 0),
                        downloaded = obj.long("downloaded", 0L),
                        uploaded = obj.long("uploaded", 0L),
                        seeders = obj.int("seeders", 0),
                        downloadSpeed = obj.long("downloadSpeed", 0L),
                        uploadSpeed = obj.long("uploadSpeed", 0L),
                        uploadDate = obj.long("uploadDate", 0L),
                        completionDate = obj.long("completionDate", 0L),
                        files = if (filesArr != null) parseMagnetFileNodes(filesArr) else emptyList()
                    )
                }
                ApiResult.Success(list)
            }
        }
    }

    suspend fun getMagnetFiles(magnetId: Long): ApiResult<List<MagnetFileNode>> {
        val res = postForm("/v4/magnet/files", listOf("id[]" to magnetId.toString()))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val magnets = res.data["magnets"].asJsonObjectList()
                val match = magnets.firstOrNull { it.long("id", -1L) == magnetId } ?: magnets.firstOrNull()
                if (match == null) {
                    return ApiResult.Success(emptyList())
                }
                val err = match.objOrNull("error")
                if (err != null) {
                    return ApiResult.Error(
                        code = err.str("code", "MAGNET_FILES_ERROR"),
                        message = err.str("message", "Could not load magnet files")
                    )
                }
                val filesArr = match.arrOrEmpty("files")
                ApiResult.Success(parseMagnetFileNodes(filesArr))
            }
        }
    }

    suspend fun deleteMagnet(magnetId: Long): ApiResult<String> {
        val res = postForm("/v4/magnet/delete", listOf("id" to magnetId.toString()))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Deleted"))
        }
    }

    suspend fun restartMagnet(magnetId: Long): ApiResult<String> {
        val res = postForm("/v4/magnet/restart", listOf("id" to magnetId.toString()))
        return when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Restarted"))
        }
    }

    // ==================== HOSTS & QUOTAS ====================

    suspend fun getHosts(): ApiResult<HostsBundle> {
        return when (val res = get("/v4/hosts", authenticated = false)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val hosts = parseServiceMap(res.data.objOrNull("hosts"), HostCategory.HOST)
                val streams = parseServiceMap(res.data.objOrNull("streams"), HostCategory.STREAM)
                val redirectors = parseServiceMap(res.data.objOrNull("redirectors"), HostCategory.REDIRECTOR)
                ApiResult.Success(HostsBundle(hosts, streams, redirectors))
            }
        }
    }

    suspend fun getHostsPriority(): ApiResult<Map<String, Int>> {
        return when (val res = get("/v4/hosts/priority", authenticated = false)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val map = buildMap<String, Int> {
                    res.data.objOrNull("hosts")?.forEach { (k, v) ->
                        val p = (v as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                        if (p != null) put(k, p)
                    }
                }
                ApiResult.Success(map)
            }
        }
    }

    suspend fun getUserHosts(): ApiResult<Map<String, HostServiceInfo>> {
        return when (val res = get("/v4.1/user/hosts", authenticated = true)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val list = parseServiceMap(res.data.objOrNull("hosts"), HostCategory.HOST)
                ApiResult.Success(list.associateBy { it.key })
            }
        }
    }

    private fun parseServiceMap(obj: JsonObject?, category: HostCategory): List<HostServiceInfo> {
        if (obj == null) return emptyList()
        return obj.entries.mapNotNull { (key, value) ->
            val item = value as? JsonObject ?: return@mapNotNull null
            val domains = item.arrOrEmpty("domains").mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            }
            HostServiceInfo(
                key = key,
                name = item.str("name", key),
                type = item.str("type", "premium"),
                category = category,
                domains = domains,
                status = item.boolOrNull("status"),
                quota = item.longOrNull("quota"),
                quotaMax = item.longOrNull("quotaMax"),
                quotaType = item.strOrNull("quotaType"),
                limitSimuDl = item.intOrNull("limitSimuDl")
            )
        }
    }

    // ==================== SAVED LINKS & HISTORY ====================

    suspend fun getSavedLinks(): ApiResult<List<UserLinkItem>> {
        return when (val res = get("/v4/user/links", authenticated = true)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(parseUserLinks(res.data.arrOrEmpty("links")))
        }
    }

    suspend fun saveLinks(links: List<String>): ApiResult<String> {
        val params = links.map { "links[]" to it }
        return when (val res = postForm("/v4/user/links/save", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Saved"))
        }
    }

    suspend fun deleteSavedLinks(links: List<String>): ApiResult<String> {
        val params = links.map { "links[]" to it }
        return when (val res = postForm("/v4/user/links/delete", params)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Deleted"))
        }
    }

    suspend fun getHistory(): ApiResult<List<UserLinkItem>> {
        return when (val res = get("/v4/user/history", authenticated = true)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(parseUserLinks(res.data.arrOrEmpty("links")))
        }
    }

    suspend fun purgeHistory(): ApiResult<String> {
        return when (val res = postForm("/v4/user/history/delete")) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.str("message", "Purged"))
        }
    }

    private fun parseUserLinks(array: JsonArray): List<UserLinkItem> {
        return array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            UserLinkItem(
                link = obj.str("link"),
                filename = obj.str("filename"),
                size = obj.long("size", 0L),
                date = obj.long("date", 0L),
                host = obj.str("host")
            )
        }
    }
}
