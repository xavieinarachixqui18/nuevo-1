package com.example.notifications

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
import com.example.MainActivity
import com.example.R
import com.example.domain.StatusChangeEvent

object StatusNotificationHelper {

    const val CHANNEL_ID = "status_changes_channel"
    const val EXTRA_TARGET_YEAR = "extra_target_year"
    const val EXTRA_TARGET_MONTH_CODE = "extra_target_month_code"
    const val EXTRA_TARGET_PROTOTYPE = "extra_target_prototype"
    private const val NOTIFICATION_ID = 4102

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_status_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_status_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showStatusChangesNotification(
        context: Context,
        changes: List<StatusChangeEvent>,
    ): Boolean {
        if (changes.isEmpty()) return false
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val first = changes.first()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_YEAR, first.year)
            putExtra(EXTRA_TARGET_MONTH_CODE, first.monthCode)
            putExtra(EXTRA_TARGET_PROTOTYPE, first.prototypeCode)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title: String
        val shortBody: String
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_status_change)
            .setColor(ContextCompat.getColor(context, R.color.dark_red_primary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (changes.size == 1) {
            title = context.getString(R.string.notif_status_single_title, first.prototypeCode)
            shortBody = if (first.detainReason.isNotBlank()) {
                context.getString(
                    R.string.notif_status_single_reason_body,
                    first.componentName,
                    first.previousStatusLabel,
                    first.newStatusLabel,
                    first.detainReason,
                )
            } else {
                context.getString(
                    R.string.notif_status_single_body,
                    first.componentName,
                    first.previousStatusLabel,
                    first.newStatusLabel,
                )
            }
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(shortBody))
        } else {
            title = context.getString(R.string.notif_status_multi_title, changes.size)
            shortBody = "${first.prototypeCode} • ${first.componentName}: ${first.previousStatusLabel} → ${first.newStatusLabel}"
            val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
            changes.take(5).forEach { change ->
                inboxStyle.addLine(
                    "${change.prototypeCode} • ${change.componentName}: ${change.previousStatusLabel} → ${change.newStatusLabel}",
                )
            }
            if (changes.size > 5) {
                inboxStyle.setSummaryText(
                    context.getString(R.string.notif_status_more_format, changes.size - 5),
                )
            }
            builder.setStyle(inboxStyle)
        }

        builder.setContentTitle(title).setContentText(shortBody)

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
            true
        }.getOrDefault(false)
    }
}
