package com.destinationalarm.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.data.model.PollingTier
import com.destinationalarm.app.ui.MainActivity
import com.destinationalarm.app.ui.alarm.AlarmActivity
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_TRACKING = "tracking_channel"
    const val CHANNEL_ALARM = "alarm_channel"
    const val CHANNEL_BATTERY = "battery_alert_channel"

    const val NOTIFICATION_ID_TRACKING = 1001
    const val NOTIFICATION_ID_ALARM = 1002
    const val NOTIFICATION_ID_BATTERY = 1003

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val trackingChannel = NotificationChannel(
            CHANNEL_TRACKING,
            "Destination Tracking",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent live distance notification while traveling"
            setShowBadge(false)
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            "Arrival Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority full-screen arrival alarm"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            enableVibration(false) // Managed directly by AlarmAudioController for escalating intensity
            setSound(null, null)   // Managed directly by AlarmAudioController on USAGE_ALARM
        }

        val batteryChannel = NotificationChannel(
            CHANNEL_BATTERY,
            "Low Battery Warnings",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts if battery drops below 15% during overnight tracking"
        }

        manager.createNotificationChannel(trackingChannel)
        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(batteryChannel)
    }

    fun buildTrackingNotification(
        context: Context,
        destinationName: String,
        distanceMeters: Float?,
        etaMinutes: Int?,
        pollingTier: PollingTier,
        earphoneOnly: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, TrackingService::class.java).apply {
                action = TrackingService.ACTION_STOP_TRACKING
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val distanceText = if (distanceMeters != null) {
            String.format(Locale.US, "Tracking: %.1f km to %s", distanceMeters / 1000f, destinationName)
        } else {
            "Tracking: Locating GPS for $destinationName"
        }

        val details = buildString {
            if (etaMinutes != null) append("ETA ~${etaMinutes} min • ")
            append(pollingTier.label)
            if (earphoneOnly) append(" • Earphone mode")
        }

        return NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(distanceText)
            .setContentText(details)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun buildAlarmNotification(
        context: Context,
        destinationName: String,
        reason: AlarmTriggerReason,
        message: String
    ): Notification {
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmActivity.EXTRA_DESTINATION_NAME, destinationName)
            putExtra(AlarmActivity.EXTRA_ALARM_MESSAGE, message)
            putExtra(AlarmActivity.EXTRA_ALARM_REASON, reason.name)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            2,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (reason) {
            AlarmTriggerReason.OVERSHOOT_DETECTED -> "OVERSHOOT ALERT: $destinationName"
            AlarmTriggerReason.ETA_REACHED -> "Arriving Soon: $destinationName"
            AlarmTriggerReason.RADIUS_REACHED -> "Destination Reached: $destinationName"
        }

        return NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
    }

    fun showLowBatteryNotification(context: Context, batteryPercent: Int, destinationName: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openAppIntent = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BATTERY)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Low Battery ($batteryPercent%) — Destination Alarm")
            .setContentText("Plug in your charger so tracking to $destinationName doesn't shut down.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        manager.notify(NOTIFICATION_ID_BATTERY, notification)
    }
}
