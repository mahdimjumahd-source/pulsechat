package com.example.service

import android.Manifest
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.notifications.PulseNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared state bridge for the active call foreground service.
 */
object ActiveCallServiceState {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _endRequested = MutableStateFlow(false)
    val endRequested: StateFlow<Boolean> = _endRequested.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    internal fun requestEnd() {
        _endRequested.value = true
    }

    fun clearEndRequest() {
        _endRequested.value = false
    }
}

/**
 * Foreground service keeping microphone and call audio active on Android 8.1, 10, 13+.
 * Uses foregroundServiceType="microphone" and posts an ongoing "مكالمة جارية" notification.
 */
class ActiveCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCallService()
                return START_NOT_STICKY
            }
            ACTION_END_FROM_NOTIFICATION -> {
                ActiveCallServiceState.requestEnd()
                stopCallService()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.app_name)
                val body = intent.getStringExtra(EXTRA_BODY)?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.notification_channel_active_call_name)
                val returnLabel = intent.getStringExtra(EXTRA_RETURN_LABEL)?.takeIf { it.isNotBlank() }
                val endLabel = intent.getStringExtra(EXTRA_END_LABEL)?.takeIf { it.isNotBlank() }

                PulseNotificationHelper.createNotificationChannels(applicationContext)
                ensureFallbackChannel()

                val notification = buildNotification(title, body, returnLabel, endLabel)
                try {
                    val hasMicPerm = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMicPerm) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(NOTIFICATION_ID, notification)
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    ActiveCallServiceState.clearEndRequest()
                    ActiveCallServiceState.setRunning(true)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start ActiveCallService foreground", e)
                    ActiveCallServiceState.setRunning(false)
                    stopSelf()
                }
            }
            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureFallbackChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_ID_ACTIVE_CALL) == null) {
                val channel = NotificationChannel(
                    PulseNotificationHelper.CHANNEL_ID_ACTIVE_CALL,
                    getString(R.string.notification_channel_active_call_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.notification_channel_active_call_description)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(
        title: String,
        body: String,
        returnLabel: String?,
        endLabel: String?,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            3001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val endIntent = Intent(this, ActiveCallService::class.java).apply {
            action = ACTION_END_FROM_NOTIFICATION
        }
        val endPending = PendingIntent.getService(
            this,
            3002,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, PulseNotificationHelper.CHANNEL_ID_ACTIVE_CALL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (!returnLabel.isNullOrBlank()) {
            builder.addAction(android.R.drawable.ic_menu_call, returnLabel, openPending)
        }
        if (!endLabel.isNullOrBlank()) {
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, endLabel, endPending)
        }
        return builder.build()
    }

    private fun stopCallService() {
        ActiveCallServiceState.setRunning(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        ActiveCallServiceState.setRunning(false)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ActiveCallService"
        private const val NOTIFICATION_ID = 4203

        const val ACTION_START = "com.example.action.ACTIVE_CALL_START"
        const val ACTION_STOP = "com.example.action.ACTIVE_CALL_STOP"
        const val ACTION_END_FROM_NOTIFICATION = "com.example.action.ACTIVE_CALL_END"

        private const val EXTRA_TITLE = "call_notif_title"
        private const val EXTRA_BODY = "call_notif_body"
        private const val EXTRA_RETURN_LABEL = "call_notif_return_label"
        private const val EXTRA_END_LABEL = "call_notif_end_label"

        fun start(
            context: Context,
            title: String,
            body: String,
            returnLabel: String? = null,
            endLabel: String? = null,
        ) {
            val intent = Intent(context, ActiveCallService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                if (!returnLabel.isNullOrBlank()) putExtra(EXTRA_RETURN_LABEL, returnLabel)
                if (!endLabel.isNullOrBlank()) putExtra(EXTRA_END_LABEL, endLabel)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to launch ActiveCallService", e)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ActiveCallService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ActiveCallServiceState.setRunning(false)
            }
        }
    }
}
