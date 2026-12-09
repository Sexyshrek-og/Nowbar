
package com.nowbar.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class NowBarService : Service() {

    companion object {
        const val CHANNEL_ID = "nowbar_live_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.nowbar.app.action.STOP_SERVICE"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNowBarNotification()

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            resolveForegroundServiceType()
        )

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nowbar Live Status",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Ongoing status notification for Nowbar"
            }

            getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    private fun buildNowBarNotification(): Notification {

        val openIntent = packageManager
            .getLaunchIntentForPackage(packageName)

        val openPendingIntent = openIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or
                    PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val stopIntent = Intent(
            this,
            NowBarService::class.java
        ).apply {
            action = ACTION_STOP
        }

        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or
                PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Nowbar Active")
            .setContentText("Running ongoing live status")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )

        if (openPendingIntent != null) {
            builder.setContentIntent(openPendingIntent)
        }

        // Android 16 promoted ongoing notification support
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                val method = builder.javaClass.getMethod(
                    "setRequestPromotedOngoing",
                    Boolean::class.javaPrimitiveType
                )
                method.invoke(builder, true)
            } catch (_: ReflectiveOperationException) {
                // Continue without promotion if unavailable
            }
        }

        return builder.build()
    }

    private fun resolveForegroundServiceType(): Int {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return 0
        }

        var serviceType = 0

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            serviceType = serviceType or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }

        return serviceType
    }
}
