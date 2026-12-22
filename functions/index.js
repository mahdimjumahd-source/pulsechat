const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-pulsecha-240f9f0f-39cc-4dfb-b930-4b50f5473380";
const MESSAGES_CHANNEL_ID = "pulsechat_messages";
const db = getFirestore(DATABASE_ID);

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

async function getUserFcmToken(uid) {
  if (!uid) return null;
  const snap = await db.collection("users").doc(uid).get();
  if (!snap.exists) return null;
  const token = snap.data()?.fcmToken;
  return typeof token === "string" && token.trim().length > 0 ? token.trim() : null;
}

async function sendToUser(uid, messageBuilder) {
  const token = await getUserFcmToken(uid);
  if (!token) {
    logger.debug("Skipping FCM push: no token for user", { uid });
    return false;
  }

  try {
    const response = await admin.messaging().send(messageBuilder(token));
    logger.debug("FCM push sent", { uid, messageId: response });
    return true;
  } catch (err) {
    const code = err?.code || err?.errorInfo?.code || "";
    if (INVALID_TOKEN_CODES.has(code)) {
      logger.warn("Removing stale FCM token", { uid, code });
      await db
        .collection("users")
        .doc(uid)
        .update({ fcmToken: FieldValue.delete() })
        .catch(() => {});
    } else {
      logger.error("Failed to send FCM push", { uid, code, message: err?.message });
    }
    return false;
  }
}

function formatMessagePreview(msg) {
  const type = String(msg.type || "text").toLowerCase();
  if (type === "image") return "📷 صورة";
  if (type === "voice" || type === "audio") return "🎤 رسالة صوتية";
  if (type === "video") return "🎥 فيديو";
  if (type === "file") {
    const name = typeof msg.mediaName === "string" && msg.mediaName.trim()
      ? `: ${msg.mediaName.trim().slice(0, 60)}`
      : "";
    return `📎 ملف${name}`;
  }
  const text = typeof msg.text === "string" ? msg.text.trim() : "";
  return (text || "رسالة جديدة").slice(0, 160);
}

/**
 * Wake up the callee's Android phone immediately (even in Doze / screen off / killed app)
 * using a high-priority FCM data message.
 */
exports.onCallCreated = onDocumentCreated(
  {
    document: "calls/{callId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const call = event.data?.data();
    if (!call || call.status !== "ringing" || !call.calleeId) return;

    const callTypeLabel = call.type === "video" ? "مكالمة فيديو واردة" : "مكالمة صوتية واردة";

    await sendToUser(call.calleeId, (token) => ({
      token,
      android: {
        priority: "high",
        ttl: 30 * 1000,
      },
      data: {
        type: "incoming_call",
        callId: event.params.callId,
        conversationId: String(call.conversationId || ""),
        callerName: String(call.callerName || "PulseChat"),
        title: String(call.callerName || "PulseChat"),
        body: callTypeLabel,
      },
    }));
  }
);

/**
 * Stop ringing on the callee's phone immediately when the call is ended/declined/accepted.
 */
exports.onCallUpdated = onDocumentUpdated(
  {
    document: "calls/{callId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after || !after.calleeId) return;
    if (before.status === after.status) return;
    if (!["ended", "declined", "accepted", "missed"].includes(after.status)) return;

    await sendToUser(after.calleeId, (token) => ({
      token,
      android: {
        priority: "high",
        ttl: 15 * 1000,
      },
      data: {
        type: "call_cancel",
        callId: event.params.callId,
      },
    }));
  }
);

/**
 * Watch conversations/{conversationId}/messages/{messageId} and automatically send
 * an FCM notification (with high-priority Android channel + data payload) to every
 * recipient other than the sender, even when the app is closed or swiped away.
 */
exports.onMessageCreated = onDocumentCreated(
  {
    document: "conversations/{conversationId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const msg = event.data?.data();
    if (!msg || msg.deletedForAll === true) return;

    const { conversationId, messageId } = event.params;
    const senderId = String(msg.senderId || "");

    // Use memberUids from the message doc, with a defensive fallback to the parent conversation doc.
    let memberUids = Array.isArray(msg.memberUids) ? msg.memberUids : [];
    if (memberUids.length === 0) {
      const convSnap = await db.collection("conversations").doc(conversationId).get();
      if (convSnap.exists && Array.isArray(convSnap.data()?.memberUids)) {
        memberUids = convSnap.data().memberUids;
      }
    }

    const recipients = [...new Set(memberUids.filter((uid) => typeof uid === "string" && uid && uid !== senderId))];
    if (recipients.length === 0) return;

    const senderName = String(msg.senderName || "PulseChat").slice(0, 80);
    const bodyText = formatMessagePreview(msg);

    const results = await Promise.all(
      recipients.map((uid) =>
        sendToUser(uid, (token) => ({
          token,
          notification: {
            title: senderName,
            body: bodyText,
          },
          android: {
            priority: "high",
            notification: {
              channelId: MESSAGES_CHANNEL_ID,
              sound: "default",
              priority: "high",
              defaultVibrateTimings: true,
              tag: conversationId,
            },
          },
          data: {
            type: "message",
            conversationId,
            messageId,
            senderId,
            senderName,
            title: senderName,
            body: bodyText,
          },
        }))
      )
    );

    const sentCount = results.filter(Boolean).length;
    logger.info("Processed new message push", {
      conversationId,
      messageId,
      recipientCount: recipients.length,
      sentCount,
    });
  }
);
