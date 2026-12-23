package de.alldebrid.material.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.alldebrid.material.AllDebridApplication
import de.alldebrid.material.MainActivity
import de.alldebrid.material.R
import de.alldebrid.material.data.model.ApiResult
import java.util.concurrent.TimeUnit

class MagnetCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AllDebridApplication ?: return Result.success()
        val settings = app.container.settingsRepository.getCurrentSettings()
        if (!settings.magnetNotifications || !app.container.repository.isLoggedIn) {
            return Result.success()
        }

        val response = app.container.repository.api.getMagnetStatus()
        val magnets = when (response) {
            is ApiResult.Success -> response.data
            is ApiResult.Error -> return Result.retry()
        }

        val readyMagnets = magnets.filter { it.isReady }
        val currentReadyIds = readyMagnets.map { it.id.toString() }.toSet()
        val knownReadyIds = app.container.settingsRepository.getNotifiedMagnetIds()

        // First run seeds currently ready magnets so we don't spam notifications for old ones
        if (knownReadyIds.isEmpty()) {
            app.container.settingsRepository.saveNotifiedMagnetIds(currentReadyIds)
            return Result.success()
        }

        val nowSeconds = System.currentTimeMillis() / 1000L
        val newlyReady = readyMagnets.filter { magnet ->
            if (magnet.id.toString() in knownReadyIds) return@filter false
            val effectiveDate = if (magnet.completionDate > 0L) magnet.completionDate else magnet.uploadDate
            effectiveDate <= 0L || (nowSeconds - effectiveDate) <= MAX_NOTIFY_AGE_SECONDS
        }
        if (newlyReady.isNotEmpty()) {
            newlyReady.forEach { magnet ->
                postReadyNotification(applicationContext, magnet.id, magnet.filename)
            }
        }

        // Persist all currently ready magnet IDs without arbitrary truncation so accounts with >200 magnets never loop
        app.container.settingsRepository.saveNotifiedMagnetIds(currentReadyIds)
        return Result.success()
    }

    private fun postReadyNotification(context: Context, magnetId: Long, filename: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_MAGNETS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            magnetId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.notification_magnet_ready_title))
            .setContentText(filename.ifBlank { "#$magnetId" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(filename.ifBlank { "#$magnetId" }))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(magnetId.toInt(), notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "magnet_ready_channel"
        const val WORK_NAME = "alldebrid_magnet_check_work"
        const val ACTION_OPEN_MAGNETS = "de.alldebrid.material.OPEN_MAGNETS"
        private const val MAX_NOTIFY_AGE_SECONDS = 24L * 60L * 60L

        fun createNotificationChannel(context: Context) {
            val name = context.getString(R.string.notification_channel_magnets_name)
            val description = context.getString(R.string.notification_channel_magnets_desc)
            val channel = NotificationChannel(
                CHANNEL_ID,
                name,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                this.description = description
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        fun syncSchedule(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (enabled) {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<MagnetCheckWorker>(
                    15, TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } else {
                workManager.cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
