package de.alldebrid.material.util

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import de.alldebrid.material.R
import de.alldebrid.material.data.local.DownloaderPreference
import de.alldebrid.material.data.local.PlayerPreference
import de.alldebrid.material.ui.player.PlayerActivity

object MediaActions {

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String, title: String? = null) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title ?: context.getString(R.string.action_share))
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun openInBrowser(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.error_no_app_found), Toast.LENGTH_SHORT).show()
        }
    }

    fun startDownload(
        context: Context,
        url: String,
        filename: String,
        preference: DownloaderPreference
    ) {
        when (preference) {
            DownloaderPreference.SYSTEM_DOWNLOAD_MANAGER -> enqueueSystemDownload(context, url, filename)
            DownloaderPreference.IDM -> openExternalDownloader(
                context = context,
                url = url,
                filename = filename,
                candidatePackages = listOf(
                    "idm.internet.download.manager.plus",
                    "idm.internet.download.manager",
                    "idm.internet.download.manager.adm.lite"
                )
            )
            DownloaderPreference.ADM -> openExternalDownloader(
                context = context,
                url = url,
                filename = filename,
                candidatePackages = listOf(
                    "com.dv.adm.pay",
                    "com.dv.adm"
                )
            )
            DownloaderPreference.MY_JDOWNLOADER -> sendToMyJDownloader(context, url, filename)
            DownloaderPreference.EXTERNAL_CHOOSER -> openExternalChooser(context, url, filename)
        }
    }

    private fun sendToMyJDownloader(context: Context, url: String, filename: String) {
        val myJdPkg = "org.appwork.myjdandroid"
        val isInstalled = runCatching { context.packageManager.getPackageInfo(myJdPkg, 0) }.isSuccess
        if (isInstalled) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
                putExtra(Intent.EXTRA_SUBJECT, filename)
                setPackage(myJdPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(sendIntent) }.isSuccess) return
        }
        Toast.makeText(
            context,
            context.getString(R.string.downloader_myjd_not_installed),
            Toast.LENGTH_SHORT
        ).show()
        shareText(context, url, filename)
    }

    private fun enqueueSystemDownload(context: Context, url: String, filename: String) {
        runCatching {
            val safeName = Formatters.sanitizeFileName(filename)
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(safeName)
                .setDescription(context.getString(R.string.app_name))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)

            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(
                context,
                context.getString(R.string.download_started, safeName),
                Toast.LENGTH_SHORT
            ).show()
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.download_failed, it.localizedMessage ?: ""),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openExternalDownloader(
        context: Context,
        url: String,
        filename: String,
        candidatePackages: List<String>
    ) {
        val pm = context.packageManager
        val matchedPkg = candidatePackages.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (matchedPkg != null) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(matchedPkg)
                putExtra("title", filename)
                putExtra("filename", filename)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (started) return
        }
        openExternalChooser(context, url, filename)
    }

    private fun openExternalChooser(context: Context, url: String, filename: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                putExtra("title", filename)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.action_download))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.error_no_app_found), Toast.LENGTH_SHORT).show()
        }
    }

    fun startStream(
        context: Context,
        url: String,
        title: String,
        preference: PlayerPreference
    ) {
        when (preference) {
            PlayerPreference.INTERNAL_MEDIA3 -> {
                val intent = PlayerActivity.createIntent(context, url, title)
                context.startActivity(intent)
            }
            PlayerPreference.VLC -> openExternalPlayer(
                context = context,
                url = url,
                title = title,
                candidatePackages = listOf("org.videolan.vlc")
            )
            PlayerPreference.MPV -> openExternalPlayer(
                context = context,
                url = url,
                title = title,
                candidatePackages = listOf("is.xyz.mpv", "live.mehiz.mpvkt")
            )
            PlayerPreference.MX_PLAYER -> openExternalPlayer(
                context = context,
                url = url,
                title = title,
                candidatePackages = listOf(
                    "com.mxtech.videoplayer.pro",
                    "com.mxtech.videoplayer.ad"
                )
            )
            PlayerPreference.EXTERNAL_CHOOSER -> openExternalPlayerChooser(context, url, title)
        }
    }

    fun openExternalPlayerChooser(context: Context, url: String, title: String) {
        val mime = if (Formatters.isLikelyAudioFile(title)) "audio/*" else "video/*"
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), mime)
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.action_stream))
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.error_no_app_found), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExternalPlayer(
        context: Context,
        url: String,
        title: String,
        candidatePackages: List<String>
    ) {
        val pm = context.packageManager
        val matchedPkg = candidatePackages.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        val mime = if (Formatters.isLikelyAudioFile(title)) "audio/*" else "video/*"
        if (matchedPkg != null) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), mime)
                setPackage(matchedPkg)
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (started) return
        }
        openExternalPlayerChooser(context, url, title)
    }
}
