# PulseChat Push Cloud Functions

Firebase Functions (v2) watching Firestore database `ai-studio-android-pulsecha-240f9f0f-39cc-4dfb-b930-4b50f5473380`:

- **`onMessageCreated`**: watches `conversations/{conversationId}/messages/{messageId}` and sends high-priority FCM notifications on channel `pulsechat_messages` (with `notification` + `data` payload) to all recipients other than the sender, cleaning up stale tokens automatically.
- **`onCallCreated`**: watches `calls/{callId}` and sends high-priority FCM `incoming_call` data messages to wake sleeping devices.
- **`onCallUpdated`**: watches `calls/{callId}` and sends `call_cancel` data messages to stop ringing when a call is ended/declined/accepted.

## Deploy

Requires Firebase **Blaze** plan on project `gen-lang-client-0060787388`:

```bash
npm install -g firebase-tools
firebase login
firebase use gen-lang-client-0060787388
npm --prefix functions install
firebase deploy --only functions
```
