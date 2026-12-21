import {
  getGenerativeModel,
  ResponseModality,
  type Content,
  type GenerativeModel,
  type Part,
} from "firebase/ai";
import { ai } from "../firebase";
import type { AppLanguageCode } from "../types";

export interface AiAttachment {
  name: string;
  mimeType: string;
  base64Data?: string;
  textContent?: string;
}

export interface AiChatMessage {
  id: string;
  role: "user" | "assistant";
  text: string;
  createdAt: number;
  attachmentName?: string;
  attachmentMimeType?: string;
  imageBase64?: string;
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
    attachment?: AiAttachment | null,
    onPartialText?: (text: string) => void
  ): Promise<AiChatMessage>;
  generateImage(
    prompt: string,
    referenceImage?: AiAttachment | null,
    labelFallback?: string
  ): Promise<AiChatMessage>;
}

const AI_HISTORY_KEY = "pulsechat_ai_history";
const PRIMARY_MODEL = "gemini-4-hydrogen";
const FALLBACK_MODEL = "gemini-3.5-flash-lite";
const IMAGE_GEN_MODEL = "gemini-nano-banana-2.1";
const PRIMARY_TIMEOUT_MS = 25_000;
const FALLBACK_TIMEOUT_MS = 35_000;
const IMAGE_GEN_TIMEOUT_MS = 60_000;
const MAX_GENERATED_IMAGE_DIM = 1024;

const SYSTEM_INSTRUCTION =
  "You are PulseChat AI Assistant, a helpful, concise, and friendly assistant inside " +
  "the PulseChat messaging app created by Mahdi. Always reply clearly in the same language " +
  "the user writes in (supporting Arabic, English, Chinese, Spanish, Russian, French, and Turkish fluently). " +
  "You can analyze images, summarize documents, translate, write messages, explain code, and answer questions thoroughly.";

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
  } catch {
    // If localStorage quota is hit by large image thumbnails, strip oldest thumbnails and retry
    try {
      const stripped = sessions.slice(0, 40).map((s) => ({
        ...s,
        messages: s.messages.map((m, idx) =>
          idx < s.messages.length - 6 ? { ...m, imageBase64: undefined } : m
        ),
      }));
      localStorage.setItem(AI_HISTORY_KEY, JSON.stringify(stripped));
    } catch {}
  }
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
let imageGenModelCache: GenerativeModel | null = null;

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

function getImageGenModel(): GenerativeModel {
  if (!ai) {
    throw new Error("FIREBASE_NOT_CONFIGURED");
  }
  if (!imageGenModelCache) {
    imageGenModelCache = getGenerativeModel(ai, {
      model: IMAGE_GEN_MODEL,
      generationConfig: {
        responseModalities: [ResponseModality.IMAGE],
      },
    });
  }
  return imageGenModelCache;
}

async function compressGeneratedImage(
  base64Data: string,
  mimeType: string
): Promise<{ base64Data: string; mimeType: string }> {
  return new Promise((resolve) => {
    const img = new window.Image();
    img.onload = () => {
      const maxDim = Math.max(img.width, img.height, 1);
      if (maxDim <= MAX_GENERATED_IMAGE_DIM && mimeType === "image/jpeg") {
        resolve({ base64Data, mimeType });
        return;
      }
      const scale = Math.min(1, MAX_GENERATED_IMAGE_DIM / maxDim);
      const w = Math.max(1, Math.round(img.width * scale));
      const h = Math.max(1, Math.round(img.height * scale));
      const canvas = document.createElement("canvas");
      canvas.width = w;
      canvas.height = h;
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        resolve({ base64Data, mimeType });
        return;
      }
      ctx.drawImage(img, 0, 0, w, h);
      const dataUrl = canvas.toDataURL("image/jpeg", 0.86);
      const compressed = dataUrl.split(",")[1];
      if (compressed) {
        resolve({ base64Data: compressed, mimeType: "image/jpeg" });
      } else {
        resolve({ base64Data, mimeType });
      }
    };
    img.onerror = () => resolve({ base64Data, mimeType });
    img.src = `data:${mimeType};base64,${base64Data}`;
  });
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

function buildUserParts(prompt: string, attachment?: AiAttachment | null): Part[] {
  const parts: Part[] = [];
  if (attachment) {
    if (attachment.mimeType.startsWith("image/") && attachment.base64Data) {
      parts.push({
        inlineData: {
          data: attachment.base64Data,
          mimeType: attachment.mimeType,
        },
      });
    } else if (attachment.textContent) {
      parts.push({
        text: `Attached file: ${attachment.name}\n\n${attachment.textContent.slice(0, 24000)}`,
      });
    } else if (attachment.base64Data) {
      parts.push({
        inlineData: {
          data: attachment.base64Data,
          mimeType: attachment.mimeType,
        },
      });
    }
  }
  const clean = prompt.trim();
  if (clean.length > 0) {
    parts.push({ text: clean });
  } else if (attachment) {
    parts.push({ text: "Please analyze this attachment and explain what it contains." });
  }
  return parts;
}

async function streamWithModel(
  model: GenerativeModel,
  history: Content[],
  parts: Part[],
  onPartialText?: (text: string) => void
): Promise<string> {
  const chat = model.startChat({ history });
  const result = await chat.sendMessageStream(parts);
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
 * Supports text, multimodal image analysis, and document/text attachments.
 * Never returns mock or placeholder replies; errors propagate directly to the UI.
 */
export const geminiAiRepository: AiRepository = {
  async reply(history, prompt, _lang, attachment, onPartialText) {
    const { primary, fallback } = getModels();
    const formattedHistory: Content[] = history
      .filter((m) => m.text.trim().length > 0 || Boolean(m.imageBase64))
      .map((m) => {
        const parts: Part[] = [];
        if (m.attachmentName && m.role === "user") {
          parts.push({ text: `[Attachment: ${m.attachmentName}]` });
        }
        if (m.text.trim().length > 0) {
          parts.push({ text: m.text });
        }
        return {
          role: m.role === "user" ? "user" : "model",
          parts,
        };
      });

    const userParts = buildUserParts(prompt, attachment);

    let text = "";
    try {
      text = await withTimeout(
        streamWithModel(primary, formattedHistory, userParts, onPartialText),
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
        streamWithModel(fallback, formattedHistory, userParts, onPartialText),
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

  async generateImage(prompt, referenceImage, labelFallback = "") {
    const cleanPrompt = prompt.trim();
    if (!cleanPrompt) {
      throw new Error("EMPTY_IMAGE_RESPONSE");
    }

    const model = getImageGenModel();
    const parts: Part[] = [];
    if (
      referenceImage &&
      referenceImage.mimeType.startsWith("image/") &&
      referenceImage.base64Data
    ) {
      parts.push({
        inlineData: {
          data: referenceImage.base64Data,
          mimeType: referenceImage.mimeType,
        },
      });
    }
    parts.push({ text: cleanPrompt });

    const result = await withTimeout(
      model.generateContent(parts),
      IMAGE_GEN_TIMEOUT_MS
    );

    const responseParts = result.response.candidates?.[0]?.content?.parts ?? [];
    const imagePart = responseParts.find(
      (p) =>
        "inlineData" in p &&
        p.inlineData?.data &&
        p.inlineData?.mimeType?.startsWith("image/")
    );

    if (!imagePart || !("inlineData" in imagePart) || !imagePart.inlineData) {
      throw new Error("EMPTY_IMAGE_RESPONSE");
    }

    const rawMime = imagePart.inlineData.mimeType || "image/png";
    const compressed = await compressGeneratedImage(imagePart.inlineData.data, rawMime);
    const ext = compressed.mimeType === "image/jpeg" ? "jpg" : "png";

    return {
      id: `img_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      role: "assistant",
      text: labelFallback,
      createdAt: Date.now(),
      attachmentName: `pulsechat_ai_${Date.now()}.${ext}`,
      attachmentMimeType: compressed.mimeType,
      imageBase64: compressed.base64Data,
    };
  },
};
