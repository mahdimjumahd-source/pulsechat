import { initializeApp, type FirebaseApp } from "firebase/app";
import { getAuth, GoogleAuthProvider, type Auth } from "firebase/auth";
import { getFirestore, type Firestore } from "firebase/firestore";
import {
  initializeAppCheck,
  ReCaptchaEnterpriseProvider,
  type AppCheck,
} from "firebase/app-check";
import { getAI, GoogleAIBackend, type AI } from "firebase/ai";

const apiKey = import.meta.env.VITE_FIREBASE_API_KEY || "";
const authDomain =
  import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
  "gen-lang-client-0060787388.firebaseapp.com";
const projectId =
  import.meta.env.VITE_FIREBASE_PROJECT_ID || "gen-lang-client-0060787388";
const storageBucket =
  import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
  "gen-lang-client-0060787388.firebasestorage.app";
const messagingSenderId =
  import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "687149314552";
const appId = import.meta.env.VITE_FIREBASE_APP_ID || "";
const recaptchaSiteKey =
  import.meta.env.VITE_RECAPTCHA_SITE_KEY ||
  "6LekpEwuAAAAAKlIvEpiCTo0dDmJi1kj6wxx_Qav";

export const FIRESTORE_DATABASE_ID =
  import.meta.env.VITE_FIREBASE_DATABASE_ID ||
  "ai-studio-android-pulsecha-240f9f0f-39cc-4dfb-b930-4b50f5473380";

export const isFirebaseConfigured = Boolean(
  apiKey &&
    apiKey !== "YOUR_FIREBASE_WEB_API_KEY" &&
    appId &&
    appId !== "YOUR_FIREBASE_WEB_APP_ID"
);

let app: FirebaseApp | null = null;
let auth: Auth | null = null;
let db: Firestore | null = null;
let appCheck: AppCheck | null = null;
let ai: AI | null = null;
const googleProvider = new GoogleAuthProvider();

if (isFirebaseConfigured) {
  app = initializeApp({
    apiKey,
    authDomain,
    projectId,
    storageBucket,
    messagingSenderId,
    appId,
  });

  // Enable App Check Debug Provider in local/dev builds before initializing App Check
  if (import.meta.env.DEV && typeof self !== "undefined") {
    const debugToken = import.meta.env.VITE_FIREBASE_APPCHECK_DEBUG_TOKEN;
    (self as unknown as Record<string, unknown>).FIREBASE_APPCHECK_DEBUG_TOKEN =
      debugToken && debugToken.trim().length > 0 ? debugToken.trim() : true;
  }

  try {
    appCheck = initializeAppCheck(app, {
      provider: new ReCaptchaEnterpriseProvider(recaptchaSiteKey),
      isTokenAutoRefreshEnabled: true,
    });
  } catch (err) {
    console.error("Failed to initialize Firebase App Check:", err);
  }

  auth = getAuth(app);
  // IMPORTANT: Always connect to the exact provisioned named database shared with Android
  db = getFirestore(app, FIRESTORE_DATABASE_ID);
  ai = getAI(app, { backend: new GoogleAIBackend() });
}

export { app, auth, db, appCheck, ai, googleProvider };
