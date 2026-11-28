package com.bernaferrari.sdkmonitor.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bernaferrari.sdkmonitor.MainActivity
import com.bernaferrari.sdkmonitor.R
import org.koin.core.annotation.Single

@Single
class NotificationManager(
    private val context: Context,
) {
    private val notificationManager = NotificationManagerCompat.from(context)

    companion object {
        private const val CHANNEL_ID_SDK_CHANGES = "sdk_changes"
        private const val NOTIFICATION_ID_SDK_CHANGE = 1001
    }

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val sdkChangesChannel =
            NotificationChannel(
                CHANNEL_ID_SDK_CHANGES,
                context.getString(R.string.sdk_change_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.sdk_change_channel_description)
            }

        val systemNotificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        systemNotificationManager.createNotificationChannel(sdkChangesChannel)
        systemNotificationManager.deleteNotificationChannel("debug")
    }

    /**
     * Show notification for SDK target change
     */
    fun showSdkChangeNotification(
        appName: String,
        packageName: String,
        oldSdk: Int,
        newSdk: Int,
        appIcon: Bitmap? = null,
    ) {
        if (!notificationManager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val pendingIntent = MainActivity.appDetailsPendingIntent(context, packageName)

        val sdkDirection = if (newSdk > oldSdk) "↗" else "↘"

        val contentText = context.getString(R.string.sdk_change_notification, oldSdk, newSdk)
        val bigText = "$appName\n$contentText"

        val notificationBuilder =
            NotificationCompat
                .Builder(context, CHANNEL_ID_SDK_CHANGES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(contentText)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setStyle(
                    NotificationCompat
                        .BigTextStyle()
                        .bigText(bigText)
                        .setBigContentTitle("$sdkDirection $appName"),
                )

        // Convert app icon to bitmap and set as large icon
        appIcon?.let { icon ->
            notificationBuilder.setLargeIcon(icon)
        }

        notificationManager.notify(
            packageName,
            NOTIFICATION_ID_SDK_CHANGE,
            notificationBuilder.build(),
        )
    }
}
