import React, { useEffect, useRef, useState } from "react";
import {
  AlertCircle,
  History,
  Plus,
  RefreshCw,
  Send,
  Sparkles,
  Trash2,
  X,
} from "lucide-react";
import type { AppLanguageCode } from "../types";
import type { Strings } from "../i18n/translations";
import {
  createAiSession,
  geminiAiRepository,
  loadAiSessions,
  saveAiSessions,
  type AiChatMessage,
  type AiChatSession,
} from "../services/aiService";
import { playClick, playReceiveMessage, playSendMessage } from "../services/soundEffects";

interface AiChatViewProps {
  t: Strings;
  lang: AppLanguageCode;
}

export const AiChatView: React.FC<AiChatViewProps> = ({ t, lang }) => {
  const [sessions, setSessions] = useState<AiChatSession[]>(() => loadAiSessions());
  const [activeId, setActiveId] = useState<string | null>(() => {
    const loaded = loadAiSessions();
    return loaded.length > 0 ? loaded[0].id : null;
  });
  const [input, setInput] = useState("");
  const [thinking, setThinking] = useState(false);
  const [streamingText, setStreamingText] = useState("");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [lastFailedPrompt, setLastFailedPrompt] = useState<string | null>(null);
  const [showHistory, setShowHistory] = useState(false);
  const endRef = useRef<HTMLDivElement | null>(null);

  const activeSession = sessions.find((s) => s.id === activeId) || null;
  const messages = activeSession?.messages || [];

  useEffect(() => {
    saveAiSessions(sessions);
  }, [sessions]);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages.length, streamingText.length, thinking]);

  function handleNewChat() {
    playClick();
    setActiveId(null);
    setErrorMsg(null);
    setLastFailedPrompt(null);
    setStreamingText("");
    setShowHistory(false);
  }

  function handleDeleteSession(id: string) {
    playClick();
    setSessions((prev) => {
      const next = prev.filter((s) => s.id !== id);
      if (activeId === id) {
        setActiveId(next.length > 0 ? next[0].id : null);
      }
      return next;
    });
  }

  async function handleSend(overridePrompt?: string, isRetry = false) {
    const clean = (overridePrompt ?? input).trim();
    if (!clean || thinking) return;

    if (!isRetry) setInput("");
    setErrorMsg(null);
    setLastFailedPrompt(null);
    setStreamingText("");
    playSendMessage();

    const userMsg: AiChatMessage = {
      id: `u_${Date.now()}`,
      role: "user",
      text: clean,
      createdAt: Date.now(),
    };

    let targetId = activeId;
    let historyBefore: AiChatMessage[] = [];

    if (!targetId) {
      const created = createAiSession(clean);
      targetId = created.id;
      const updated = {
        ...created,
        messages: [userMsg],
        updatedAt: Date.now(),
      };
      setSessions((prev) => [updated, ...prev]);
      setActiveId(targetId);
    } else {
      const existing = sessions.find((s) => s.id === targetId);
      const rawHistory = existing?.messages || [];
      historyBefore = isRetry
        ? rawHistory.filter(
            (m, i) => !(i === rawHistory.length - 1 && m.role === "user" && m.text === clean)
          )
        : rawHistory;
      setSessions((prev) =>
        prev
          .map((s) =>
            s.id === targetId
              ? {
                  ...s,
                  messages: [...historyBefore, userMsg],
                  updatedAt: Date.now(),
                }
              : s
          )
          .sort((a, b) => b.updatedAt - a.updatedAt)
      );
    }

    setThinking(true);
    try {
      const reply = await geminiAiRepository.reply(
        historyBefore,
        clean,
        lang,
        (partial) => {
          setStreamingText(partial);
        }
      );
      setSessions((prev) =>
        prev
          .map((s) =>
            s.id === targetId
              ? {
                  ...s,
                  messages: [...s.messages, reply],
                  updatedAt: Date.now(),
                }
              : s
          )
          .sort((a, b) => b.updatedAt - a.updatedAt)
      );
      playReceiveMessage();
    } catch (err) {
      console.error("Gemini AI error:", err);
      const raw = err instanceof Error ? err.message : String(err);
      if (raw === "AI_TIMEOUT") {
        setErrorMsg(t.aiErrorTimeout);
      } else if (raw === "EMPTY_MODEL_RESPONSE") {
        setErrorMsg(t.aiErrorEmpty);
      } else if (raw === "FIREBASE_NOT_CONFIGURED") {
        setErrorMsg(t.missingConfigBody);
      } else {
        setErrorMsg(`${t.aiErrorConnection} ${raw}`);
      }
      setLastFailedPrompt(clean);
    } finally {
      setStreamingText("");
      setThinking(false);
    }
  }

  return (
    <div className="flex h-full flex-col bg-[#F5F8F7] dark:bg-[#0B1412]">
      {/* Header */}
      <header className="flex items-center justify-between gap-2 border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-4 py-3">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-[#096E5E] to-[#18B86A] text-white shadow-sm">
            <Sparkles className="h-5 w-5" />
          </div>
          <div className="min-w-0">
            <div className="truncate font-bold text-sm sm:text-base">{t.tabAi}</div>
            <div className="truncate text-[11px] text-slate-500">
              {activeSession ? activeSession.title : t.aiWelcomeTitle}
            </div>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            onClick={() => {
              playClick();
              setShowHistory((v) => !v);
            }}
            className="flex h-10 items-center gap-1.5 rounded-full border border-slate-200 dark:border-slate-700 px-3 text-xs font-semibold hover:bg-slate-100 dark:hover:bg-[#1B2E29] transition"
            aria-label={t.aiHistoryTitle}
            title={t.aiHistoryTitle}
          >
            <History className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
            <span className="hidden sm:inline">{t.aiHistoryTitle}</span>
          </button>
          <button
            onClick={handleNewChat}
            className="flex h-10 items-center gap-1.5 rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-3.5 text-xs font-semibold shadow-sm transition"
            aria-label={t.aiNewChat}
            title={t.aiNewChat}
          >
            <Plus className="h-4 w-4" />
            <span>{t.aiNewChat}</span>
          </button>
        </div>
      </header>

      {/* Messages Area */}
      <div className="flex-1 overflow-y-auto px-4 py-4 space-y-3">
        {messages.length === 0 && !thinking && !streamingText ? (
          <div className="flex h-full flex-col items-center justify-center text-center space-y-3 py-10 px-4">
            <div className="flex h-16 w-16 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
              <Sparkles className="h-8 w-8" />
            </div>
            <h2 className="text-lg font-bold">{t.aiWelcomeTitle}</h2>
            <p className="max-w-sm text-xs sm:text-sm text-slate-500 leading-relaxed">
              {t.aiWelcomeSubtitle}
            </p>
          </div>
        ) : (
          messages.map((msg) => {
            const isUser = msg.role === "user";
            const timeStr = new Date(msg.createdAt).toLocaleTimeString([], {
              hour: "2-digit",
              minute: "2-digit",
            });
            return (
              <div
                key={msg.id}
                className={`flex ${isUser ? "justify-end" : "justify-start"}`}
              >
                <div
                  className={`max-w-[82%] sm:max-w-[68%] rounded-2xl px-4 py-2.5 shadow-sm ${
                    isUser
                      ? "bg-[#D9F5EC] text-[#0B2E26] dark:bg-[#14473B] dark:text-[#E5F7F1]"
                      : "bg-white text-[#12211D] dark:bg-[#192B26] dark:text-[#E5F0EC] border border-slate-200/70 dark:border-slate-700/60"
                  }`}
                >
                  {!isUser && (
                    <div className="mb-1 flex items-center gap-1.5 text-[11px] font-bold text-[#096E5E] dark:text-[#43CFAF]">
                      <Sparkles className="h-3.5 w-3.5" />
                      <span>{t.tabAi}</span>
                    </div>
                  )}
                  <p className="text-sm whitespace-pre-wrap break-words leading-relaxed">
                    {msg.text}
                  </p>
                  <div className="mt-1 text-end text-[10px] opacity-60">{timeStr}</div>
                </div>
              </div>
            );
          })
        )}

        {streamingText && (
          <div className="flex justify-start">
            <div className="max-w-[82%] sm:max-w-[68%] rounded-2xl px-4 py-2.5 shadow-sm bg-white text-[#12211D] dark:bg-[#192B26] dark:text-[#E5F0EC] border border-slate-200/70 dark:border-slate-700/60">
              <div className="mb-1 flex items-center gap-1.5 text-[11px] font-bold text-[#096E5E] dark:text-[#43CFAF]">
                <Sparkles className="h-3.5 w-3.5" />
                <span>{t.tabAi}</span>
              </div>
              <p className="text-sm whitespace-pre-wrap break-words leading-relaxed">
                {streamingText}
              </p>
            </div>
          </div>
        )}

        {thinking && !streamingText && (
          <div className="flex justify-start">
            <div className="inline-flex items-center gap-2 rounded-2xl bg-white dark:bg-[#192B26] border border-slate-200/70 dark:border-slate-700/60 px-4 py-2.5 text-xs text-slate-600 dark:text-slate-300 shadow-sm">
              <span className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-[#096E5E] border-t-transparent" />
              <span>{t.aiThinking}</span>
            </div>
          </div>
        )}
        <div ref={endRef} />
      </div>

      {/* Real Error Banner (never replaced with mock/demo replies) */}
      {errorMsg && (
        <div className="mx-3 mb-2 flex items-start gap-2.5 rounded-2xl border border-red-300/70 dark:border-red-800 bg-red-50 dark:bg-red-950/40 px-3.5 py-2.5 text-xs text-red-900 dark:text-red-200">
          <AlertCircle className="h-4 w-4 shrink-0 mt-0.5 text-red-600 dark:text-red-400" />
          <div className="flex-1 min-w-0">
            <div className="font-bold">{t.aiErrorTitle}</div>
            <p className="mt-0.5 break-words leading-relaxed">{errorMsg}</p>
          </div>
          {lastFailedPrompt && (
            <button
              onClick={() => handleSend(lastFailedPrompt, true)}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-red-600/10 hover:bg-red-600/20 text-red-700 dark:text-red-300 transition"
              aria-label={t.aiRetry}
              title={t.aiRetry}
            >
              <RefreshCw className="h-4 w-4" />
            </button>
          )}
        </div>
      )}

      {/* Composer */}
      <div className="border-t border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-3 py-2.5 flex items-center gap-2">
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey) {
              e.preventDefault();
              handleSend();
            }
          }}
          placeholder={t.aiInputHint}
          className="flex-1 rounded-full border border-slate-200 dark:border-slate-700 bg-[#F5F8F7] dark:bg-[#0B1412] px-4 py-2.5 text-sm outline-none focus:border-[#096E5E]"
        />
        <button
          onClick={() => handleSend()}
          disabled={!input.trim() || thinking}
          className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[#096E5E] hover:bg-[#075347] text-white disabled:opacity-40 transition"
          aria-label={t.send}
        >
          <Send className="h-5 w-5" />
        </button>
      </div>

      {/* History Drawer Modal */}
      {showHistory && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-3xl bg-white dark:bg-[#12201C] p-5 shadow-2xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">{t.aiHistoryTitle}</h3>
              <button
                onClick={() => setShowHistory(false)}
                className="rounded-full p-2 hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
                aria-label={t.close}
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {sessions.length === 0 ? (
              <p className="py-8 text-center text-sm text-slate-500">{t.aiEmptyHistory}</p>
            ) : (
              <div className="max-h-80 space-y-2 overflow-y-auto">
                {sessions.map((s) => {
                  const selected = s.id === activeId;
                  return (
                    <div
                      key={s.id}
                      className={`flex items-center gap-2 rounded-2xl border p-2.5 transition ${
                        selected
                          ? "border-[#096E5E] bg-[#D4F2EA]/70 dark:bg-[#144239]"
                          : "border-slate-200/70 dark:border-slate-700/70 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
                      }`}
                    >
                      <button
                        onClick={() => {
                          playClick();
                          setActiveId(s.id);
                          setErrorMsg(null);
                          setLastFailedPrompt(null);
                          setShowHistory(false);
                        }}
                        className="flex-1 min-w-0 text-start"
                      >
                        <div className="truncate text-sm font-semibold">{s.title}</div>
                        <div className="text-[11px] text-slate-500">
                          {new Date(s.updatedAt).toLocaleString()}
                        </div>
                      </button>
                      <button
                        onClick={() => handleDeleteSession(s.id)}
                        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40 transition"
                        aria-label={t.aiDeleteChat}
                        title={t.aiDeleteChat}
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
