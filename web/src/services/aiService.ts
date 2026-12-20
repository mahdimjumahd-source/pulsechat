import type { AppLanguageCode } from "../types";

export interface AiChatMessage {
  id: string;
  role: "user" | "assistant";
  text: string;
  createdAt: number;
  isPlaceholder?: boolean;
}

export interface AiChatSession {
  id: string;
  title: string;
  updatedAt: number;
  messages: AiChatMessage[];
}

export interface AiRepository {
  reply(history: AiChatMessage[], prompt: string, lang: AppLanguageCode): Promise<AiChatMessage>;
}

const AI_HISTORY_KEY = "pulsechat_ai_history";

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

/**
 * Placeholder repository used because Firebase AI Logic setup was declined.
 * All replies are clearly labeled as sample responses until live Gemini via
 * Firebase AI Logic is enabled.
 */
export const placeholderAiRepository: AiRepository = {
  async reply(_history, prompt, lang) {
    await new Promise((r) => window.setTimeout(r, 450));
    const snippet = prompt.trim().slice(0, 120);
    const text = buildSampleReply(snippet, lang);
    return {
      id: `msg_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      role: "assistant",
      text,
      createdAt: Date.now(),
      isPlaceholder: true,
    };
  },
};

function buildSampleReply(snippet: string, lang: AppLanguageCode): string {
  switch (lang) {
    case "ar":
      return `[رد تجريبي — يتطلب تفعيل Firebase AI Logic للاتصال بـ Gemini]\n\nاستلمت رسالتك: "${snippet}"\n\nعند تفعيل Firebase AI Logic في إعدادات المشروع، سيعود هذا المساعد لتقديم ردود ذكية فورية وحقيقية بالكامل باللغة العربية وباقي اللغات السبع. يمكنك الآن تجربة الواجهة وحفظ سجل محادثاتك محلياً.`;
    case "zh":
      return `[示例回复 — 需要启用 Firebase AI Logic 才能连接 Gemini]\n\n已收到你的消息：“${snippet}”\n\n启用 Firebase AI Logic 后，此助手将通过 Gemini 提供真实的智能回复。目前你可以在本地测试聊天并保存对话记录。`;
    case "es":
      return `[Respuesta de ejemplo — requiere Firebase AI Logic para conectar con Gemini]\n\nRecibí tu mensaje: "${snippet}"\n\nCuando habilites Firebase AI Logic, este asistente responderá en tiempo real con Gemini. Por ahora puedes probar el chat y guardar tu historial localmente.`;
    case "ru":
      return `[Пример ответа — для работы Gemini требуется Firebase AI Logic]\n\nПолучено сообщение: «${snippet}»\n\nПосле включения Firebase AI Logic этот ассистент будет отвечать через Gemini в реальном времени. Сейчас вы можете тестировать интерфейс и сохранять историю локально.`;
    case "fr":
      return `[Réponse d'exemple — Firebase AI Logic requis pour Gemini]\n\nMessage reçu : « ${snippet} »\n\nUne fois Firebase AI Logic activé, cet assistant répondra en direct via Gemini. Vous pouvez dès maintenant tester l'interface et sauvegarder l'historique localement.`;
    case "tr":
      return `[Örnek yanıt — Gemini için Firebase AI Logic gerekli]\n\nMesajınız alındı: "${snippet}"\n\nFirebase AI Logic etkinleştirildiğinde bu asistan Gemini ile canlı yanıt verecektir. Şimdilik sohbeti deneyebilir ve geçmişi yerel olarak kaydedebilirsiniz.`;
    default:
      return `[Sample reply — Firebase AI Logic required for live Gemini]\n\nReceived your message: "${snippet}"\n\nOnce Firebase AI Logic is enabled in project setup, this assistant will provide real live Gemini responses. For now, you can test the chat flow and save conversation history locally.`;
  }
}
