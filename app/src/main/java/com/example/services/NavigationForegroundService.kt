package com.example.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow

object NavigationServiceBridge {
    val stopNavigationEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
}

class NavigationForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "tegas_live_navigation"
        const val NOTIFICATION_ID = 4108

        const val ACTION_START_OR_UPDATE = "com.example.action.NAV_START_OR_UPDATE"
        const val ACTION_STOP = "com.example.action.NAV_STOP"

        const val EXTRA_INSTRUCTION = "extra_instruction"
        const val EXTRA_SUBTEXT = "extra_subtext"
        const val EXTRA_PROGRESS = "extra_progress"
        const val EXTRA_DESTINATION = "extra_destination"

        fun startOrUpdate(
            context: Context,
            instruction: String,
            subText: String,
            progressPercent: Int,
            destinationLabel: String
        ) {
            val hasLoc = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            if (!hasLoc) return

            val intent = Intent(context, NavigationForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_INSTRUCTION, instruction)
                putExtra(EXTRA_SUBTEXT, subText)
                putExtra(EXTRA_PROGRESS, progressPercent.coerceIn(0, 100))
                putExtra(EXTRA_DESTINATION, destinationLabel)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, NavigationForegroundService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            NavigationServiceBridge.stopNavigationEvents.tryEmit(Unit)
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val instruction = intent?.getStringExtra(EXTRA_INSTRUCTION) ?: "Turn-by-turn navigation active"
        val subText = intent?.getStringExtra(EXTRA_SUBTEXT) ?: "Follow route on Tega's Map"
        val destination = intent?.getStringExtra(EXTRA_DESTINATION) ?: "Destination"
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0

        val notification = buildMiniNavigatorNotification(
            instruction = instruction,
            subText = subText,
            destination = destination,
            progressPercent = progress
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
        }

        return START_STICKY
    }

    private fun stopSelfCleanly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun buildMiniNavigatorNotification(
        instruction: String,
        subText: String,
        destination: String,
        progressPercent: Int
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, NavigationForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(instruction)
            .setContentText(subText)
            .setSubText("To $destination")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(instruction)
                    .bigText("$subText\nHeading to $destination")
            )
            .setProgress(100, progressPercent, false)
            .setColor(0xFF007B83.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Open Map", openPending)
            .addAction(0, "End Route", stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Mini Navigator",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent live turn-by-turn mini navigator bar while navigating."
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }
}
