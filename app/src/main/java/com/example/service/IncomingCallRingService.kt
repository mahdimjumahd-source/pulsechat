package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.PulseSoundEngine
import com.example.notifications.PulseNotificationHelper

/**
 * Rings continuously with vibration, WakeLock, and a full-screen incoming call notification
 * (with Answer and Decline buttons) so the callee hears and sees incoming calls even when
 * the app is backgrounded or the phone screen is off.
 */
class IncomingCallRingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private val timeoutRunnable = Runnable {
        stopRingingAndService()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRingingAndService()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val callerName = intent.getStringExtra(EXTRA_CALLER_NAME)
                    ?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name)
                val body = intent.getStringExtra(EXTRA_BODY)
                    ?.takeIf { it.isNotBlank() } ?: getString(R.string.notification_channel_calls_name)
                val answerLabel = intent.getStringExtra(EXTRA_ANSWER_LABEL)
                    ?.takeIf { it.isNotBlank() } ?: "رد"
                val declineLabel = intent.getStringExtra(EXTRA_DECLINE_LABEL)
                    ?.takeIf { it.isNotBlank() } ?: "رفض"

                PulseNotificationHelper.createNotificationChannels(applicationContext)
                acquireWakeLock()

                val notification = buildIncomingCallNotification(
                    callId = callId,
                    callerName = callerName,
                    body = body,
                    answerLabel = answerLabel,
                    declineLabel = declineLabel,
                )

                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start IncomingCallRingService foreground", e)
                }

                PulseSoundEngine.startIncomingCallRingtone(applicationContext)

                handler.removeCallbacks(timeoutRunnable)
                handler.postDelayed(timeoutRunnable, RING_TIMEOUT_MS)
            }
            else -> stopRingingAndService()
        }
        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "pulsechat:incoming_call_wakelock",
            )
            wl.setReferenceCounted(false)
            wl.acquire(RING_TIMEOUT_MS + 5_000L)
            wakeLock = wl
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wake lock for incoming call", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun buildIncomingCallNotification(
        callId: String,
        callerName: String,
        body: String,
        answerLabel: String,
        declineLabel: String,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ID, callId)
        }
        val openPending = PendingIntent.getActivity(
            this,
            4001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val answerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ID, callId)
            putExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ACTION, "accept")
        }
        val answerPending = PendingIntent.getActivity(
            this,
            4002,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val declineIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ID, callId)
            putExtra(PulseNotificationHelper.EXTRA_INCOMING_CALL_ACTION, "decline")
        }
        val declinePending = PendingIntent.getActivity(
            this,
            4003,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, PulseNotificationHelper.CHANNEL_ID_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.notification_accent))
            .setContentTitle(callerName)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, declineLabel, declinePending)
            .addAction(android.R.drawable.ic_menu_call, answerLabel, answerPending)
            .build()
    }

    private fun stopRingingAndService() {
        handler.removeCallbacks(timeoutRunnable)
        PulseSoundEngine.stopIncomingCallRingtone(applicationContext)
        releaseWakeLock()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeoutRunnable)
        PulseSoundEngine.stopIncomingCallRingtone(applicationContext)
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "IncomingCallRingSvc"
        private const val NOTIFICATION_ID = 4204
        private const val RING_TIMEOUT_MS = 45_000L

        const val ACTION_START = "com.example.action.INCOMING_CALL_RING_START"
        const val ACTION_STOP = "com.example.action.INCOMING_CALL_RING_STOP"

        private const val EXTRA_CALL_ID = "extra_ring_call_id"
        private const val EXTRA_CALLER_NAME = "extra_ring_caller_name"
        private const val EXTRA_BODY = "extra_ring_body"
        private const val EXTRA_ANSWER_LABEL = "extra_ring_answer_label"
        private const val EXTRA_DECLINE_LABEL = "extra_ring_decline_label"

        fun start(
            context: Context,
            callId: String,
            callerName: String,
            body: String,
        ) {
            val intent = Intent(context, IncomingCallRingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_BODY, body)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start IncomingCallRingService", e)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, IncomingCallRingService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                PulseSoundEngine.stopIncomingCallRingtone(context)
            }
        }
    }
}
