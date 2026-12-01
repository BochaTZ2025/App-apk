package com.example.core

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
import com.example.data.model.EntryAlert
import com.example.data.model.SignalManagementNotification

object NotificationHelper {
    const val CHANNEL_ID = "fx_vision_entry_alerts"
    private const val CHANNEL_NAME = "Entry & Signal Management Alerts"
    private const val CHANNEL_DESC = "Real-time AI entry signals, TP/SL hits, breakeven triggers, and market shift alerts."

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showEntryAlertNotification(context: Context, alert: EntryAlert) {
        val typeTag = alert.tradeTypeEnum.shortLabel
        val title = "[$typeTag] ${alert.pair} ${alert.timeframe} • ${alert.bias} (${alert.confidence}%)"
        val body = "Entry: ${alert.entryZone} | SL: ${alert.stopLoss} | TP1: ${alert.tp1} (${alert.riskReward})"
        postNotification(
            context = context,
            notifId = alert.id.hashCode(),
            title = title,
            body = body,
            bigText = "$body\n${alert.summary}"
        )
    }

    fun showSignalManagementNotification(context: Context, event: SignalManagementNotification) {
        postNotification(
            context = context,
            notifId = event.id.hashCode(),
            title = event.title,
            body = event.message,
            bigText = event.message
        )
    }

    private fun postNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String,
        bigText: String
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_signal)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; safe no-op
        }
    }
}
