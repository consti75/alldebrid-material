package de.alldebrid.material.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import de.alldebrid.material.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val size: Long,
    val sha256: String = "",
    val isPrerelease: Boolean = false,
    val notes: List<String> = emptyList()
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File, val needsPermission: Boolean = false) : UpdateState
    data class DownloadFailed(val info: UpdateInfo) : UpdateState
}

/**
 * In-app updater modeled after Fichier M3:
 * Checks GitHub Releases for newer APK versions (including pre-releases when enabled),
 * verifies SHA-256 and package name, and launches the Android package installer via FileProvider.
 */
class AppUpdater private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("app_updater", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    /** Runs at most once per day on app start when auto-update is enabled. */
    fun checkOnStart(enabled: Boolean, includePrereleases: Boolean) {
        if (!enabled || _state.value != UpdateState.Idle) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK, 0L) in 0 until DAY_MS) return
        job = scope.launch {
            val found = runCatching { fetch(includePrereleases) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrElse { return@launch }
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            if (found != null &&
                found.version != prefs.getString(KEY_SKIPPED, null) &&
                _state.value == UpdateState.Idle
            ) {
                _state.value = UpdateState.Available(found)
            }
        }
    }

    /** Manual check from Account & Settings: always displays a result dialog. */
    fun checkNow(includePrereleases: Boolean) {
        if (_state.value is UpdateState.Downloading) return
        job?.cancel()
        _state.value = UpdateState.Checking
        job = scope.launch {
            _state.value = try {
                val found = fetch(includePrereleases)
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                found?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateState.CheckFailed
            }
        }
    }

    fun download(info: UpdateInfo) {
        job?.cancel()
        _state.value = UpdateState.Downloading(info, 0f)
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { downloadApk(info) }
                _state.value = UpdateState.Ready(info, file)
                install()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = UpdateState.DownloadFailed(info)
            }
        }
    }

    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = ready.copy(needsPermission = true)
            start(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
            return
        }
        _state.value = ready.copy(needsPermission = false)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", ready.file)
        start(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    /** Resume installation automatically once the user grants unknown-sources permission. */
    fun onResume() {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (ready.needsPermission && context.packageManager.canRequestPackageInstalls()) {
            install()
        }
    }

    fun skip(info: UpdateInfo) {
        prefs.edit().putString(KEY_SKIPPED, info.version).apply()
        close()
    }

    fun close() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    private fun start(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AllDebrid-M3/${BuildConfig.VERSION_NAME}")
        }

    private suspend fun fetch(includePrereleases: Boolean): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = openConnection(RELEASES_API)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            findUpdate(
                json = body,
                installed = BuildConfig.VERSION_NAME,
                includePrereleases = includePrereleases
            )
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadApk(info: UpdateInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "update.part")
        val conn = openConnection(info.apkUrl)
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.size
            if (total > MAX_APK_SIZE) throw IOException("APK too large")
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastPercent = -1

            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        downloaded += read
                        if (downloaded > MAX_APK_SIZE) throw IOException("APK too large")
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt() else 0
                        if (percent != lastPercent) {
                            lastPercent = percent
                            withContext(Dispatchers.Main) {
                                if (_state.value is UpdateState.Downloading) {
                                    _state.value = UpdateState.Downloading(info, (percent / 100f).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }

            if (info.size > 0L && downloaded != info.size) throw IOException("Incomplete download")
            if (info.sha256.isNotEmpty()) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(info.sha256, ignoreCase = true)) throw IOException("SHA-256 mismatch")
            }

            val finalFile = File(dir, "alldebrid-m3-${info.version}.apk")
            if (!part.renameTo(finalFile)) throw IOException("Rename failed")

            val pkgName = context.packageManager.getPackageArchiveInfo(finalFile.path, 0)?.packageName
            if (pkgName != context.packageName) {
                finalFile.delete()
                throw IOException("Package mismatch")
            }
            return finalFile
        } finally {
            part.delete()
            conn.disconnect()
        }
    }

    companion object {
        private const val RELEASES_API = "https://api.github.com/repos/consti75/alldebrid-material/releases?per_page=20"
        const val RELEASES_PAGE = "https://github.com/consti75/alldebrid-material/releases"
        private const val DOWNLOAD_PREFIX = "https://github.com/consti75/alldebrid-material/releases/download/"
        private const val APK_MIME = "application/vnd.android.package-archive"
        private const val DAY_MS = 86_400_000L
        private const val MAX_APK_SIZE = 200L * 1024L * 1024L
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_SKIPPED = "skipped_version"

        @Volatile
        private var instance: AppUpdater? = null

        fun get(context: Context): AppUpdater = instance ?: synchronized(this) {
            instance ?: AppUpdater(context.applicationContext).also { instance = it }
        }

        private data class SemVer(
            val core: List<Int>,
            val pre: List<String>
        ) : Comparable<SemVer> {
            override fun compareTo(other: SemVer): Int {
                for (i in 0 until maxOf(core.size, other.core.size)) {
                    val d = core.getOrElse(i) { 0 } - other.core.getOrElse(i) { 0 }
                    if (d != 0) return d
                }
                if (pre.isEmpty() && other.pre.isEmpty()) return 0
                if (pre.isEmpty()) return 1 // 1.0.0 > 1.0.0-pre.2
                if (other.pre.isEmpty()) return -1
                for (i in 0 until maxOf(pre.size, other.pre.size)) {
                    val a = pre.getOrNull(i) ?: return -1
                    val b = other.pre.getOrNull(i) ?: return 1
                    val ai = a.toIntOrNull()
                    val bi = b.toIntOrNull()
                    val cmp = when {
                        ai != null && bi != null -> ai.compareTo(bi)
                        ai != null -> -1
                        bi != null -> 1
                        else -> a.compareTo(b, ignoreCase = true)
                    }
                    if (cmp != 0) return cmp
                }
                return 0
            }
        }

        private fun parseSemVer(raw: String): SemVer? {
            val cleaned = raw.trim().removePrefix("v").removeSuffix("-debug")
            val parts = cleaned.split("-", limit = 2)
            val core = parts[0].split(".").map { it.toIntOrNull() ?: return null }.takeIf { it.isNotEmpty() }
                ?: return null
            val pre = if (parts.size == 2 && parts[1].isNotBlank()) parts[1].split(".") else emptyList()
            return SemVer(core, pre)
        }

        fun isNewer(candidate: String, installed: String): Boolean {
            val a = parseSemVer(candidate) ?: return false
            val b = parseSemVer(installed) ?: return false
            return a > b
        }

        internal fun findUpdate(
            json: String,
            installed: String,
            includePrereleases: Boolean
        ): UpdateInfo? {
            val array = JSONArray(json)
            val candidates = (0 until array.length()).map { array.getJSONObject(it) }
                .filter { rel ->
                    val isDraft = rel.optBoolean("draft", false)
                    val isPre = rel.optBoolean("prerelease", false)
                    val tag = rel.optString("tag_name")
                    !isDraft && (includePrereleases || !isPre) && isNewer(tag, installed)
                }
                .sortedWith { x, y ->
                    val vx = parseSemVer(x.optString("tag_name"))
                    val vy = parseSemVer(y.optString("tag_name"))
                    when {
                        vx == null && vy == null -> 0
                        vx == null -> 1
                        vy == null -> -1
                        else -> vy.compareTo(vx)
                    }
                }

            val (release, asset) = candidates.firstNotNullOfOrNull { rel ->
                findApkAsset(rel)?.let { rel to it }
            } ?: return null

            val digest = asset.optString("digest")
                .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                ?.substringAfter(":")
                ?.lowercase()
                .orEmpty()

            return UpdateInfo(
                version = release.optString("tag_name").removePrefix("v"),
                apkUrl = asset.getString("browser_download_url"),
                size = asset.optLong("size", 0L),
                sha256 = digest,
                isPrerelease = release.optBoolean("prerelease", false),
                notes = parseReleaseNotes(release.optString("body"))
            )
        }

        private fun findApkAsset(release: JSONObject): JSONObject? {
            val assets = release.optJSONArray("assets") ?: return null
            return (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { asset ->
                asset.optString("name").endsWith(".apk", ignoreCase = true) &&
                    asset.optString("browser_download_url").startsWith(DOWNLOAD_PREFIX)
            }
        }

        private fun parseReleaseNotes(body: String): List<String> {
            return body.lines()
                .map { it.trim() }
                .filter { it.startsWith("- ") || it.startsWith("* ") }
                .map { line ->
                    line.drop(2)
                        .replace("**", "")
                        .replace("`", "")
                        .trim()
                }
                .filter { it.isNotEmpty() }
                .take(12)
        }
    }
}
