# PulseChat Web App (React + Vite)

Browser version of **PulseChat**, connected to the exact same Firebase project (`gen-lang-client-0060787388`) and named Firestore database (`ai-studio-android-pulsecha-240f9f0f-39cc-4dfb-b930-4b50f5473380`) as the native Android app.

## Setup

1. Copy `.env.example` to `.env`:
   ```bash
   cp .env.example .env
   ```
2. Open **Firebase Console → Project Settings → Your apps → Web app** and fill in:
   - `VITE_FIREBASE_API_KEY`
   - `VITE_FIREBASE_APP_ID`
3. Install dependencies and start the dev server:
   ```bash
   npm install
   npm run dev
   ```
4. Build for production:
   ```bash
   npm run build
   ```

## Notes
- Starts completely empty — no demo accounts, no mock chats, and no guest mode.
- Real-time 1:1 & group messaging, unique `PX-XXXXXX` account ID, QR code generation & camera scanning, 7 languages (Arabic RTL default), dark/light themes, and WebRTC voice/video calls using Google STUN servers (add a TURN server for strict NAT networks).
