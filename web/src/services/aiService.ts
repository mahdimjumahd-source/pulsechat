import { getGenerativeModel, type Content, type GenerativeModel } from "firebase/ai";
import { ai } from "../firebase";
import type { AppLanguageCode } from "../types";

export interface AiChatMessage {
  id: string;
  role: "user" | "assistant";
  text: string;
  createdAt: number;
}

export interface AiChatSession {
  id: string;
  title: string;
  updatedAt: number;
  messages: AiChatMessage[];
}

export interface AiRepository {
  reply(
    history: AiChatMessage[],
    prompt: string,
    lang: AppLanguageCode,
    onPartialText?: (text: string) => void
  ): Promise<AiChatMessage>;
}

const AI_HISTORY_KEY = "pulsechat_ai_history";
const PRIMARY_MODEL = "gemini-4-hydrogen";
const FALLBACK_MODEL = "gemini-3.5-flash-lite";
const PRIMARY_TIMEOUT_MS = 25_000;
const FALLBACK_TIMEOUT_MS = 35_000;

const SYSTEM_INSTRUCTION =
  "You are PulseChat AI Assistant, a helpful, concise, and friendly assistant inside " +
  "the PulseChat messaging app created by Mahdi. Always reply clearly in the same language " +
  "the user writes in (supporting Arabic, English, Chinese, Spanish, Russian, French, and Turkish fluently).";

const TRANSIENT_STATUS_RE = /\b(?:429|503|504)\b/;
const NON_TRANSIENT_STATUS_RE = /\b(?:400|401|403)\b/;
const TRANSIENT_PHRASES = [
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
  "timeout",
];

export function loadAiSessions(): AiChatSession[] {
  try {
    const raw = localStorage.getItem(AI_HISTORY_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveAiSessions(sessions: AiChatSession[]) {
  try {
    localStorage.setItem(AI_HISTORY_KEY, JSON.stringify(sessions.slice(0, 50)));
  } catch {}
}

export function createAiSession(title: string): AiChatSession {
  return {
    id: `ai_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    title: title.slice(0, 42) || "PulseChat AI",
    updatedAt: Date.now(),
    messages: [],
  };
}

let primaryModelCache: GenerativeModel | null = null;
let fallbackModelCache: GenerativeModel | null = null;

function getModels(): { primary: GenerativeModel; fallback: GenerativeModel } {
  if (!ai) {
    throw new Error("FIREBASE_NOT_CONFIGURED");
  }
  if (!primaryModelCache) {
    primaryModelCache = getGenerativeModel(ai, {
      model: PRIMARY_MODEL,
      systemInstruction: SYSTEM_INSTRUCTION,
    });
  }
  if (!fallbackModelCache) {
    fallbackModelCache = getGenerativeModel(ai, {
      model: FALLBACK_MODEL,
      systemInstruction: SYSTEM_INSTRUCTION,
    });
  }
  return { primary: primaryModelCache, fallback: fallbackModelCache };
}

function isTransientError(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err)).toLowerCase();
  if (msg.includes("app check") || NON_TRANSIENT_STATUS_RE.test(msg)) {
    return false;
  }
  return (
    TRANSIENT_STATUS_RE.test(msg) ||
    TRANSIENT_PHRASES.some((phrase) => msg.includes(phrase))
  );
}

async function withTimeout<T>(promise: Promise<T>, ms: number): Promise<T> {
  let timer: number | undefined;
  try {
    return await Promise.race([
      promise,
      new Promise<never>((_, reject) => {
        timer = window.setTimeout(() => reject(new Error("AI_TIMEOUT")), ms);
      }),
    ]);
  } finally {
    if (timer !== undefined) window.clearTimeout(timer);
  }
}

async function streamWithModel(
  model: GenerativeModel,
  history: Content[],
  prompt: string,
  onPartialText?: (text: string) => void
): Promise<string> {
  const chat = model.startChat({ history });
  const result = await chat.sendMessageStream(prompt);
  let full = "";
  for await (const chunk of result.stream) {
    const delta = chunk.text();
    if (delta) {
      full += delta;
      onPartialText?.(full);
    }
  }
  return full.trim();
}

/**
 * Live Gemini repository backed by Firebase AI Logic (`firebase/ai`) and App Check.
 * Never returns mock or placeholder replies; errors propagate directly to the UI.
 */
export const geminiAiRepository: AiRepository = {
  async reply(history, prompt, _lang, onPartialText) {
    const { primary, fallback } = getModels();
    const formattedHistory: Content[] = history
      .filter((m) => m.text.trim().length > 0)
      .map((m) => ({
        role: m.role === "user" ? "user" : "model",
        parts: [{ text: m.text }],
      }));

    let text = "";
    try {
      text = await withTimeout(
        streamWithModel(primary, formattedHistory, prompt, onPartialText),
        PRIMARY_TIMEOUT_MS
      );
    } catch (err) {
      if (!isTransientError(err)) {
        throw err;
      }
      console.warn(
        `Primary model (${PRIMARY_MODEL}) hit transient error; falling back to ${FALLBACK_MODEL}`,
        err
      );
      text = await withTimeout(
        streamWithModel(fallback, formattedHistory, prompt, onPartialText),
        FALLBACK_TIMEOUT_MS
      );
    }

    if (!text) {
      throw new Error("EMPTY_MODEL_RESPONSE");
    }

    return {
      id: `msg_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      role: "assistant",
      text,
      createdAt: Date.now(),
    };
  },
};
