package com.example.service

import android.util.Log
import com.example.R
import com.example.notifications.PulseNotificationHelper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives Firebase Cloud Messaging pushes in foreground and background/closed states.
 * Data messages always invoke onMessageReceived(); notification messages use
 * default_notification_channel_id ("pulsechat_default") automatically when in background.
 */
class PulseFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        PulseNotificationHelper.saveFcmToken(applicationContext, token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        PulseNotificationHelper.createNotificationChannels(applicationContext)

        val data = remoteMessage.data
        val type = data["type"].orEmpty()

        if (type == "call_cancel" || type == "call_ended" || type == "call_declined") {
            IncomingCallRingService.stop(applicationContext)
            return
        }

        val isCall = type == "call" ||
            type == "incoming_call" ||
            type == "voice_call" ||
            type == "video_call" ||
            !data["callId"].isNullOrBlank()

        val title = remoteMessage.notification?.title
            ?: data["title"]
            ?: data["callerName"]
            ?: data["senderName"]
            ?: getString(R.string.app_name)
        val body = remoteMessage.notification?.body
            ?: data["body"]
            ?: data["message"]
            ?: if (isCall) getString(R.string.notification_channel_calls_name) else ""

        if (body.isBlank() && remoteMessage.notification == null) return

        if (isCall) {
            val callId = data["callId"].orEmpty()
            IncomingCallRingService.start(
                context = applicationContext,
                callId = callId,
                callerName = title,
                body = body,
            )
            return
        }

        val conversationId = data["conversationId"]
        val targetTab = when (type) {
            "friend_request" -> PulseNotificationHelper.TAB_FRIENDS
            else -> if (!conversationId.isNullOrBlank()) PulseNotificationHelper.TAB_CHATS else null
        }

        val notificationKey = conversationId
            ?: data["requestId"]
            ?: remoteMessage.messageId
            ?: System.currentTimeMillis().toString()

        PulseNotificationHelper.showNotification(
            context = applicationContext,
            title = title,
            body = body,
            notificationId = notificationKey.hashCode(),
            conversationId = conversationId,
            targetTab = targetTab,
            isCall = false,
        )
    }

    companion object {
        private const val TAG = "PulseFCMService"
    }
}
