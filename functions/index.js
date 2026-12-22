const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const { getFirestore } = require("firebase-admin/firestore");

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-pulsecha-240f9f0f-39cc-4dfb-b930-4b50f5473380";
const db = getFirestore(DATABASE_ID);

async function getUserFcmToken(uid) {
  if (!uid) return null;
  const snap = await db.collection("users").doc(uid).get();
  if (!snap.exists) return null;
  const token = snap.data()?.fcmToken;
  return typeof token === "string" && token.trim().length > 0 ? token.trim() : null;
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
    if (!call || call.status !== "ringing") return;

    const token = await getUserFcmToken(call.calleeId);
    if (!token) return;

    const callTypeLabel = call.type === "video" ? "مكالمة فيديو واردة" : "مكالمة صوتية واردة";

    await admin.messaging().send({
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
    });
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
    if (!before || !after) return;
    if (before.status === after.status) return;
    if (!["ended", "declined", "accepted", "missed"].includes(after.status)) return;

    const token = await getUserFcmToken(after.calleeId);
    if (!token) return;

    await admin.messaging().send({
      token,
      android: {
        priority: "high",
        ttl: 15 * 1000,
      },
      data: {
        type: "call_cancel",
        callId: event.params.callId,
      },
    });
  }
);

/**
 * Send high-priority FCM push notifications for new chat messages to offline/background recipients.
 */
exports.onMessageCreated = onDocumentCreated(
  {
    document: "conversations/{conversationId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const msg = event.data?.data();
    if (!msg) return;
    const recipients = Array.isArray(msg.memberUids)
      ? msg.memberUids.filter((uid) => uid && uid !== msg.senderId)
      : [];
    if (recipients.length === 0) return;

    const bodyText =
      msg.type === "image"
        ? "📷 صورة"
        : msg.type === "voice"
        ? "🎤 رسالة صوتية"
        : msg.type === "file"
        ? "📎 ملف"
        : String(msg.text || "رسالة جديدة").slice(0, 160);

    await Promise.all(
      recipients.map(async (uid) => {
        const token = await getUserFcmToken(uid);
        if (!token) return;
        await admin.messaging().send({
          token,
          android: {
            priority: "high",
          },
          data: {
            type: "message",
            conversationId: event.params.conversationId,
            senderName: String(msg.senderName || "PulseChat"),
            title: String(msg.senderName || "PulseChat"),
            body: bodyText,
          },
        }).catch(() => {});
      })
    );
  }
);
