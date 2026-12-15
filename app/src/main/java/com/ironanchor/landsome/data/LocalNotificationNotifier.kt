package com.ironanchor.landsome.data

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
import com.ironanchor.landsome.MainActivity
import com.ironanchor.landsome.R

/**
 * Posts local Android status-bar notifications when a moderator approves or rejects
 * a seller's listing verification (zero Firebase dependency; respects Android 13+ permission).
 */
object LocalNotificationNotifier {
    const val CHANNEL_VERIFICATION_UPDATES = "landsome_verification_updates"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_VERIFICATION_UPDATES) != null) return
        val channel = NotificationChannel(
            CHANNEL_VERIFICATION_UPDATES,
            "Listing Verification Updates",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when a Landsome moderator approves or rejects your listing verification."
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notifyVerificationUpdate(context: Context, notification: WorkspaceNotification) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(
            context,
            notification.id.hashCode(),
            launchIntent,
            pendingFlags,
        )
        val built = NotificationCompat.Builder(context, CHANNEL_VERIFICATION_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_landsome)
            .setContentTitle(notification.title)
            .setContentText(notification.summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.summary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notification.id.hashCode(), built)
        } catch (_: SecurityException) {
            // Permission revoked at runtime; in-app Updates tab and toast still remain available.
        }
    }
}
