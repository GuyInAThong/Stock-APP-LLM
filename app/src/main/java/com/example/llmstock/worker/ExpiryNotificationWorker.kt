package com.example.llmstock.worker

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
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.llmstock.MainActivity
import com.example.llmstock.R
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.model.ExpirySummary
import com.example.llmstock.data.model.expirySummary
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.util.IsoDate
import com.example.llmstock.util.LocaleHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Posts one summary notification for expired and expiring stock, when the user switched this on. */
@HiltWorker
class ExpiryNotificationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: StockRepository,
    private val settingsManager: SettingsManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val settings = settingsManager.appSettingsFlow.first()
        if (!settings.expiryNotifications) return Result.success()
        val summary = expirySummary(repository.getAllItems().first(), IsoDate.today(), settings.expiryLeadDays)
        val manager = NotificationManagerCompat.from(applicationContext)
        if (summary.isEmpty) {
            manager.cancel(NOTIFICATION_ID)
            return Result.success()
        }
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed) show(manager, summary, settings.language)
        return Result.success()
    }

    private fun show(manager: NotificationManagerCompat, summary: ExpirySummary, language: String) {
        val context = LocaleHelper.createLocalizedContext(applicationContext, language)
        val resources = context.resources
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_expiry),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
        val counts = listOfNotNull(
            summary.expired.size.takeIf { it > 0 }
                ?.let { resources.getQuantityString(R.plurals.notification_expired, it, it) },
            summary.soon.size.takeIf { it > 0 }
                ?.let { resources.getQuantityString(R.plurals.notification_soon, it, it) }
        ).joinToString(" • ")
        val details = listOfNotNull(
            summary.expired.takeIf { it.isNotEmpty() }
                ?.let { context.getString(R.string.notification_expired_names, it.joinToString()) },
            summary.soon.takeIf { it.isNotEmpty() }
                ?.let { context.getString(R.string.notification_soon_names, it.joinToString()) }
        ).joinToString("\n")
        val open = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_expiry_title))
            .setContentText(counts)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            android.util.Log.w("ExpiryNotify", "Notification permission was withdrawn", e)
        }
    }

    private companion object {
        const val CHANNEL_ID = "expiry"
        const val NOTIFICATION_ID = 1001
    }
}
