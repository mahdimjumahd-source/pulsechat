import type { AppLanguageCode } from "../types";
import {
  createAiSession,
  geminiAiRepository,
  loadAiSessions,
  saveAiSessions,
  type AiAttachment,
  type AiChatMessage,
  type AiChatSession,
} from "./aiService";
import { playClick, playReceiveMessage, playSendMessage } from "./soundEffects";

export interface PendingAiRetry {
  prompt: string;
  attachment: AiAttachment | null;
  sessionId: string;
  isImageGen?: boolean;
  labelFallback?: string;
}

export type AiErrorKind =
  | { type: "timeout" }
  | { type: "empty" }
  | { type: "image_timeout" }
  | { type: "image_empty" }
  | { type: "missing_config" }
  | { type: "connection"; detail: string };

export interface AiChatStoreState {
  sessions: AiChatSession[];
  activeId: string | null;
  thinking: boolean;
  generatingImage: boolean;
  thinkingSessionId: string | null;
  streamingText: string;
  error: AiErrorKind | null;
  lastFailed: PendingAiRetry | null;
  completedCounter: number;
}

type Listener = () => void;

const initialSessions = loadAiSessions();

let state: AiChatStoreState = {
  sessions: initialSessions,
  activeId: initialSessions.length > 0 ? initialSessions[0].id : null,
  thinking: false,
  generatingImage: false,
  thinkingSessionId: null,
  streamingText: "",
  error: null,
  lastFailed: null,
  completedCounter: 0,
};

const listeners = new Set<Listener>();

function emit(patch: Partial<AiChatStoreState>) {
  state = { ...state, ...patch };
  listeners.forEach((l) => l());
}

/**
 * Module-level persistent store for PulseChat AI Assistant.
 * Keeping Gemini streaming and image generation outside React component state ensures
 * switching from the AI tab to Chats and back NEVER cancels or drops an in-flight reply.
 */
export const aiChatStore = {
  getState(): AiChatStoreState {
    return state;
  },

  subscribe(listener: Listener): () => void {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },

  startNewChat() {
    playClick();
    emit({ activeId: null, error: null, lastFailed: null });
  },

  selectSession(sessionId: string) {
    playClick();
    emit({ activeId: sessionId, error: null, lastFailed: null });
  },

  deleteSession(sessionId: string) {
    playClick();
    const next = state.sessions.filter((s) => s.id !== sessionId);
    saveAiSessions(next);
    emit({
      sessions: next,
      activeId:
        state.activeId === sessionId
          ? next.length > 0
            ? next[0].id
            : null
          : state.activeId,
    });
  },

  async sendPrompt(opts: {
    rawText: string;
    lang: AppLanguageCode;
    attachment?: AiAttachment | null;
    isRetry?: boolean;
    targetSessionOverride?: string | null;
  }) {
    const clean = opts.rawText.trim();
    const attachment = opts.attachment ?? null;
    if ((!clean && !attachment) || state.thinking) return;

    playSendMessage();

    const targetCandidate = opts.targetSessionOverride ?? state.activeId;
    const existing = targetCandidate
      ? state.sessions.find((s) => s.id === targetCandidate) || null
      : null;

    let sessionId: string;
    let historyBefore: AiChatMessage[] = [];
    let updatedSessions: AiChatSession[];

    const userMsg: AiChatMessage = {
      id: `u_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      role: "user",
      text: clean,
      createdAt: Date.now(),
      attachmentName: attachment?.name,
      attachmentMimeType: attachment?.mimeType,
      imageBase64: attachment?.mimeType.startsWith("image/")
        ? attachment.base64Data
        : undefined,
    };

    if (!existing) {
      const created = createAiSession(clean || attachment?.name || "PulseChat AI");
      sessionId = created.id;
      const newSession: AiChatSession = {
        ...created,
        messages: [userMsg],
        updatedAt: Date.now(),
      };
      updatedSessions = [newSession, ...state.sessions];
    } else {
      sessionId = existing.id;
      historyBefore = opts.isRetry
        ? existing.messages.filter(
            (m, i) =>
              !(i === existing.messages.length - 1 && m.role === "user" && m.text === clean)
          )
        : existing.messages;
      updatedSessions = state.sessions
        .map((s) =>
          s.id === sessionId
            ? {
                ...s,
                messages: [...historyBefore, userMsg],
                updatedAt: Date.now(),
              }
            : s
        )
        .sort((a, b) => b.updatedAt - a.updatedAt);
    }

    saveAiSessions(updatedSessions);
    emit({
      sessions: updatedSessions,
      activeId: sessionId,
      thinking: true,
      generatingImage: false,
      thinkingSessionId: sessionId,
      streamingText: "",
      error: null,
      lastFailed: null,
    });

    try {
      const reply = await geminiAiRepository.reply(
        historyBefore,
        clean,
        opts.lang,
        attachment,
        (partial) => {
          if (state.thinkingSessionId === sessionId) {
            emit({ streamingText: partial });
          }
        }
      );
      const nextSessions = state.sessions
        .map((s) =>
          s.id === sessionId
            ? {
                ...s,
                messages: [...s.messages, reply],
                updatedAt: Date.now(),
              }
            : s
        )
        .sort((a, b) => b.updatedAt - a.updatedAt);
      saveAiSessions(nextSessions);
      playReceiveMessage();
      emit({
        sessions: nextSessions,
        thinking: false,
        generatingImage: false,
        thinkingSessionId: null,
        streamingText: "",
        completedCounter: state.completedCounter + 1,
      });
    } catch (err) {
      console.error("Gemini AI error:", err);
      const raw = err instanceof Error ? err.message : String(err);
      let error: AiErrorKind;
      if (raw === "AI_TIMEOUT") {
        error = { type: "timeout" };
      } else if (raw === "EMPTY_MODEL_RESPONSE") {
        error = { type: "empty" };
      } else if (raw === "FIREBASE_NOT_CONFIGURED") {
        error = { type: "missing_config" };
      } else {
        error = { type: "connection", detail: raw };
      }
      emit({
        thinking: false,
        generatingImage: false,
        thinkingSessionId: null,
        streamingText: "",
        error,
        lastFailed: { prompt: clean, attachment, sessionId, isImageGen: false },
      });
    }
  },

  async generateImage(opts: {
    rawPrompt: string;
    referenceImage?: AiAttachment | null;
    labelFallback: string;
    isRetry?: boolean;
    targetSessionOverride?: string | null;
  }) {
    const clean = opts.rawPrompt.trim();
    const refImg = opts.referenceImage?.mimeType.startsWith("image/")
      ? opts.referenceImage
      : null;
    if (!clean || state.thinking) return;

    playSendMessage();

    const targetCandidate = opts.targetSessionOverride ?? state.activeId;
    const existing = targetCandidate
      ? state.sessions.find((s) => s.id === targetCandidate) || null
      : null;

    let sessionId: string;
    let updatedSessions: AiChatSession[];

    const userMsg: AiChatMessage = {
      id: `u_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      role: "user",
      text: clean,
      createdAt: Date.now(),
      attachmentName: refImg?.name,
      attachmentMimeType: refImg?.mimeType,
      imageBase64: refImg?.base64Data,
    };

    if (!existing) {
      const created = createAiSession(clean || opts.labelFallback);
      sessionId = created.id;
      const newSession: AiChatSession = {
        ...created,
        messages: [userMsg],
        updatedAt: Date.now(),
      };
      updatedSessions = [newSession, ...state.sessions];
    } else {
      sessionId = existing.id;
      const historyBefore = opts.isRetry
        ? existing.messages.filter(
            (m, i) =>
              !(i === existing.messages.length - 1 && m.role === "user" && m.text === clean)
          )
        : existing.messages;
      updatedSessions = state.sessions
        .map((s) =>
          s.id === sessionId
            ? {
                ...s,
                messages: [...historyBefore, userMsg],
                updatedAt: Date.now(),
              }
            : s
        )
        .sort((a, b) => b.updatedAt - a.updatedAt);
    }

    saveAiSessions(updatedSessions);
    emit({
      sessions: updatedSessions,
      activeId: sessionId,
      thinking: true,
      generatingImage: true,
      thinkingSessionId: sessionId,
      streamingText: "",
      error: null,
      lastFailed: null,
    });

    try {
      const reply = await geminiAiRepository.generateImage(
        clean,
        refImg,
        opts.labelFallback
      );
      const nextSessions = state.sessions
        .map((s) =>
          s.id === sessionId
            ? {
                ...s,
                messages: [...s.messages, reply],
                updatedAt: Date.now(),
              }
            : s
        )
        .sort((a, b) => b.updatedAt - a.updatedAt);
      saveAiSessions(nextSessions);
      playReceiveMessage();
      emit({
        sessions: nextSessions,
        thinking: false,
        generatingImage: false,
        thinkingSessionId: null,
        streamingText: "",
        completedCounter: state.completedCounter + 1,
      });
    } catch (err) {
      console.error("Gemini Image Generation error:", err);
      const raw = err instanceof Error ? err.message : String(err);
      let error: AiErrorKind;
      if (raw === "AI_TIMEOUT") {
        error = { type: "image_timeout" };
      } else if (raw === "EMPTY_IMAGE_RESPONSE") {
        error = { type: "image_empty" };
      } else if (raw === "FIREBASE_NOT_CONFIGURED") {
        error = { type: "missing_config" };
      } else {
        error = { type: "connection", detail: raw };
      }
      emit({
        thinking: false,
        generatingImage: false,
        thinkingSessionId: null,
        streamingText: "",
        error,
        lastFailed: {
          prompt: clean,
          attachment: refImg,
          sessionId,
          isImageGen: true,
          labelFallback: opts.labelFallback,
        },
      });
    }
  },

  regenerateLastReply(lang: AppLanguageCode) {
    if (state.thinking || !state.activeId) return;
    const session = state.sessions.find((s) => s.id === state.activeId);
    if (!session) return;
    const lastUserIdx = [...session.messages]
      .map((m, i) => (m.role === "user" ? i : -1))
      .filter((i) => i >= 0)
      .pop();
    if (lastUserIdx === undefined) return;
    const lastUserMsg = session.messages[lastUserIdx];
    const historyBefore = session.messages.slice(0, lastUserIdx);

    const trimmed = state.sessions.map((s) =>
      s.id === session.id
        ? { ...s, messages: historyBefore, updatedAt: Date.now() }
        : s
    );
    saveAiSessions(trimmed);
    emit({ sessions: trimmed });

    const rebuiltAttachment: AiAttachment | null = lastUserMsg.imageBase64
      ? {
          name: lastUserMsg.attachmentName || "image.jpg",
          mimeType: lastUserMsg.attachmentMimeType || "image/jpeg",
          base64Data: lastUserMsg.imageBase64,
        }
      : null;

    void this.sendPrompt({
      rawText: lastUserMsg.text,
      lang,
      attachment: rebuiltAttachment,
      targetSessionOverride: session.id,
    });
  },
};
