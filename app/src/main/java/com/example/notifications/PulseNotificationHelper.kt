package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.NotificationTone
import com.example.audio.PulseSoundEngine

/**
 * Centralized Android 8.0+ / 8.1+ notification channel and builder helper.
 * Registers IMPORTANCE_HIGH channels with custom Over-the-Horizon inspired WAV tones
 * (one channel per selectable tone so Android 8.1+ honors tone selection cleanly).
 */
object PulseNotificationHelper {
    const val CHANNEL_ID_DEFAULT = "pulsechat_default"

    const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val TAB_FRIENDS = "friends"
    const val TAB_CHATS = "chats"

    private const val PREFS_NAME = "pulsechat_notifications"
    private const val KEY_FCM_TOKEN = "fcm_token"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val baseName = context.getString(R.string.notification_channel_name)
        val descriptionText = context.getString(R.string.notification_channel_description)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        NotificationTone.entries.forEach { tone ->
            val channelId = tone.channelId
            if (notificationManager.getNotificationChannel(channelId) != null) return@forEach

            val soundUri = Uri.parse(
                "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${tone.rawResId}"
            )
            val label = when (tone) {
                NotificationTone.HORIZON -> baseName
                NotificationTone.CRYSTAL -> "$baseName • Crystal"
                NotificationTone.BREEZE -> "$baseName • Breeze"
                NotificationTone.PULSE -> "$baseName • Pulse"
            }

            val channel = NotificationChannel(
                channelId,
                label,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = descriptionText
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 80, 120)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(soundUri, audioAttributes)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun showNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        conversationId: String? = null,
        targetTab: String? = null,
        isCall: Boolean = false,
    ) {
        createNotificationChannels(context)
        if (!canPostNotifications(context)) return

        val tone = PulseSoundEngine.selectedNotificationTone
        val channelId = if (isCall) CHANNEL_ID_DEFAULT else tone.channelId
        val soundUri = Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${tone.rawResId}"
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!conversationId.isNullOrBlank()) {
                putExtra(EXTRA_CONVERSATION_ID, conversationId)
            }
            if (!targetTab.isNullOrBlank()) {
                putExtra(EXTRA_TARGET_TAB, targetTab)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (isCall) NotificationCompat.CATEGORY_CALL
                else NotificationCompat.CATEGORY_MESSAGE
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        // Pre-Oreo fallback for custom sound & vibration control
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(soundUri)
            if (PulseSoundEngine.vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 140, 80, 120))
            }
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun saveFcmToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, token)
            .apply()
    }

    fun getSavedFcmToken(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FCM_TOKEN, null)
    }
}
