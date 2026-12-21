import React, { useEffect, useRef, useState, useSyncExternalStore } from "react";
import {
  AlertCircle,
  ClipboardPaste,
  Copy,
  Download,
  FileText,
  History,
  Image as ImageIcon,
  Mic,
  MicOff,
  Palette,
  Paperclip,
  Plus,
  RefreshCw,
  Send,
  Sparkles,
  Trash2,
  X,
} from "lucide-react";
import type { AppLanguageCode } from "../types";
import type { Strings } from "../i18n/translations";
import type { AiAttachment } from "../services/aiService";
import { aiChatStore } from "../services/aiChatStore";
import { playClick } from "../services/soundEffects";
import { scheduleScrollToBottom } from "../hooks/useVisualViewport";

interface AiChatViewProps {
  t: Strings;
  lang: AppLanguageCode;
  onNotify?: (msg: string) => void;
}

const MAX_FILE_BYTES = 4 * 1024 * 1024; // 4 MB
const MAX_IMAGE_DIM = 1280;

async function compressImageToAttachment(file: File): Promise<AiAttachment | null> {
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new window.Image();
      img.onload = () => {
        const scale = Math.min(1, MAX_IMAGE_DIM / Math.max(img.width, img.height, 1));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement("canvas");
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext("2d");
        if (!ctx) {
          resolve(null);
          return;
        }
        ctx.drawImage(img, 0, 0, w, h);
        const dataUrl = canvas.toDataURL("image/jpeg", 0.78);
        const base64 = dataUrl.split(",")[1] || "";
        resolve({
          name: file.name || "image.jpg",
          mimeType: "image/jpeg",
          base64Data: base64,
        });
      };
      img.onerror = () => resolve(null);
      img.src = String(reader.result);
    };
    reader.onerror = () => resolve(null);
    reader.readAsDataURL(file);
  });
}

async function readFileToAttachment(file: File): Promise<AiAttachment | null> {
  if (file.size > MAX_FILE_BYTES) return null;
  const isText =
    file.type.startsWith("text/") ||
    file.type === "application/json" ||
    /\.(md|csv|txt|js|ts|py|kt|java|html|css|json)$/i.test(file.name);
  if (isText) {
    const textContent = await file.text();
    return {
      name: file.name,
      mimeType: file.type || "text/plain",
      textContent,
    };
  }
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = String(reader.result || "");
      const base64Data = dataUrl.split(",")[1] || "";
      resolve({
        name: file.name,
        mimeType: file.type || "application/octet-stream",
        base64Data,
      });
    };
    reader.onerror = () => resolve(null);
    reader.readAsDataURL(file);
  });
}

export const AiChatView: React.FC<AiChatViewProps> = ({ t, lang, onNotify }) => {
  const storeState = useSyncExternalStore(
    aiChatStore.subscribe,
    aiChatStore.getState,
    aiChatStore.getState
  );

  const [input, setInput] = useState("");
  const [attachment, setAttachment] = useState<AiAttachment | null>(null);
  const [showHistory, setShowHistory] = useState(false);
  const [listening, setListening] = useState(false);
  const [imageGenMode, setImageGenMode] = useState(false);
  const imageInputRef = useRef<HTMLInputElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const focusScrollTimerRef = useRef<number | null>(null);
  const recognitionRef = useRef<{ stop: () => void } | null>(null);

  const activeSession =
    storeState.sessions.find((s) => s.id === storeState.activeId) || null;
  const messages = activeSession?.messages || [];
  const isThinkingHere =
    storeState.thinking && storeState.thinkingSessionId === storeState.activeId;
  const streamingHere = isThinkingHere ? storeState.streamingText : "";

  useEffect(() => {
    const rafId = scheduleScrollToBottom(scrollContainerRef.current, "auto");
    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
    };
  }, [messages.length, streamingHere.length, isThinkingHere]);

  useEffect(() => {
    return () => {
      recognitionRef.current?.stop();
      if (focusScrollTimerRef.current !== null) {
        window.clearTimeout(focusScrollTimerRef.current);
      }
    };
  }, []);

  function handleInputFocus() {
    scheduleScrollToBottom(scrollContainerRef.current, "auto");
    if (focusScrollTimerRef.current !== null) {
      window.clearTimeout(focusScrollTimerRef.current);
    }
    focusScrollTimerRef.current = window.setTimeout(() => {
      scheduleScrollToBottom(scrollContainerRef.current, "auto");
    }, 240);
  }

  function handleSend() {
    const clean = input.trim();
    if (storeState.thinking) return;

    if (imageGenMode) {
      if (!clean) return;
      const refImg = attachment?.mimeType.startsWith("image/") ? attachment : null;
      setInput("");
      setAttachment(null);
      void aiChatStore.generateImage({
        rawPrompt: clean,
        referenceImage: refImg,
        labelFallback: t.aiGeneratedImageLabel,
      });
      return;
    }

    if (!clean && !attachment) return;
    const promptToSend =
      !clean && attachment?.mimeType.startsWith("image/")
        ? t.aiImagePromptHint
        : clean;
    const att = attachment;
    setInput("");
    setAttachment(null);
    void aiChatStore.sendPrompt({
      rawText: promptToSend,
      lang,
      attachment: att,
    });
  }

  function handleDownloadImage(base64Data: string, mimeType: string, filename?: string) {
    try {
      const ext = mimeType === "image/jpeg" ? "jpg" : "png";
      const link = document.createElement("a");
      link.href = `data:${mimeType};base64,${base64Data}`;
      link.download = filename || `pulsechat_ai_${Date.now()}.${ext}`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      playClick();
      onNotify?.(t.aiImageSaved);
    } catch {
      onNotify?.(t.aiImageSaveFailed);
    }
  }

  async function handleImageSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    if (file.size > MAX_FILE_BYTES * 2.5) {
      onNotify?.(t.aiFileTooLarge);
      return;
    }
    const att = await compressImageToAttachment(file);
    if (att) {
      playClick();
      setAttachment(att);
    } else {
      onNotify?.(t.aiFileTooLarge);
    }
  }

  async function handleFileSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    const att = await readFileToAttachment(file);
    if (att) {
      playClick();
      setAttachment(att);
    } else {
      onNotify?.(t.aiFileTooLarge);
    }
  }

  function handleVoiceToggle() {
    playClick();
    if (listening) {
      recognitionRef.current?.stop();
      setListening(false);
      return;
    }
    const win = window as unknown as Record<string, unknown>;
    const SpeechRec = (win.SpeechRecognition || win.webkitSpeechRecognition) as
      | (new () => {
          lang: string;
          interimResults: boolean;
          continuous: boolean;
          onresult: (ev: { results: ArrayLike<{ 0: { transcript: string } }> }) => void;
          onerror: () => void;
          onend: () => void;
          start: () => void;
          stop: () => void;
        })
      | undefined;
    if (!SpeechRec) {
      onNotify?.(t.aiVoiceUnsupported);
      return;
    }
    const rec = new SpeechRec();
    rec.lang = lang === "ar" ? "ar-SA" : lang;
    rec.interimResults = false;
    rec.continuous = false;
    rec.onresult = (ev) => {
      const last = ev.results[ev.results.length - 1];
      const spoken = last?.[0]?.transcript?.trim();
      if (spoken) {
        setInput((prev) => (prev.trim() ? `${prev.trim()} ${spoken}` : spoken));
      }
    };
    rec.onerror = () => setListening(false);
    rec.onend = () => setListening(false);
    recognitionRef.current = rec;
    setListening(true);
    rec.start();
  }

  async function handleCopy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      playClick();
      onNotify?.(t.aiCopiedReply);
    } catch {}
  }

  const errorText = storeState.error
    ? storeState.error.type === "timeout"
      ? t.aiErrorTimeout
      : storeState.error.type === "empty"
      ? t.aiErrorEmpty
      : storeState.error.type === "image_timeout"
      ? t.aiImageGenTimeout
      : storeState.error.type === "image_empty"
      ? t.aiImageGenEmpty
      : storeState.error.type === "missing_config"
      ? t.missingConfigBody
      : `${t.aiErrorConnection} ${storeState.error.detail}`
    : null;

  return (
    <div className="flex h-full min-h-0 flex-col overflow-hidden bg-transparent">
      {/* Hidden pickers */}
      <input
        ref={imageInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={handleImageSelected}
      />
      <input
        ref={fileInputRef}
        type="file"
        accept=".pdf,.txt,.md,.csv,.json,.js,.ts,.py,.kt,.java,.html,.css,application/pdf,text/*"
        className="hidden"
        onChange={handleFileSelected}
      />

      {/* Futuristic Glass Header */}
      <header className="glass-panel shrink-0 flex items-center justify-between gap-2 rounded-b-3xl border-b px-4 py-3">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="aurora-gradient-btn flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white">
            <Sparkles className="h-5 w-5" />
          </div>
          <div className="min-w-0">
            <div className="truncate font-bold text-sm sm:text-base">
              {activeSession ? activeSession.title : t.aiWelcomeTitle}
            </div>
            {storeState.thinking && (
              <div className="text-[11px] font-semibold text-[#007B68] dark:text-[#00E5B4]">
                {storeState.generatingImage ? t.aiGeneratingImage : t.aiThinking}
              </div>
            )}
          </div>
        </div>
        <div className="flex items-center gap-2">
          <button
            onClick={() => {
              playClick();
              setShowHistory(true);
            }}
            className="glass-card flex h-10 items-center gap-1.5 rounded-full px-3.5 text-xs font-bold text-[#007B68] dark:text-[#00E5B4] hover:scale-105 transition"
            aria-label={t.aiHistoryTitle}
            title={t.aiHistoryTitle}
          >
            <History className="h-4 w-4" />
            <span className="hidden sm:inline">{t.aiHistoryTitle}</span>
          </button>
          <button
            onClick={() => {
              aiChatStore.startNewChat();
              setShowHistory(false);
            }}
            className="aurora-gradient-btn flex h-10 items-center gap-1.5 rounded-full text-white px-4 text-xs font-bold hover:scale-105 transition"
            aria-label={t.aiNewChat}
            title={t.aiNewChat}
          >
            <Plus className="h-4 w-4" />
            <span className="hidden sm:inline">{t.aiNewChat}</span>
          </button>
        </div>
      </header>

      {/* Aurora Mode Switcher Pills */}
      <div className="shrink-0 flex items-center justify-center px-4 pt-2.5 pb-1">
        <div className="glass-card inline-flex items-center gap-1 rounded-full p-1">
          <button
            onClick={() => {
              playClick();
              setImageGenMode(false);
            }}
            className={`flex items-center gap-1.5 rounded-full px-4 py-1.5 text-xs font-bold transition ${
              !imageGenMode
                ? "aurora-gradient-btn text-white shadow-sm"
                : "text-slate-600 dark:text-[#8FB8B5] hover:text-[#007B68] dark:hover:text-[#00E5B4]"
            }`}
          >
            <Sparkles className="h-3.5 w-3.5" />
            <span>{t.aiModeChat}</span>
          </button>
          <button
            onClick={() => {
              playClick();
              setImageGenMode(true);
            }}
            className={`flex items-center gap-1.5 rounded-full px-4 py-1.5 text-xs font-bold transition ${
              imageGenMode
                ? "aurora-gradient-btn text-white shadow-sm"
                : "text-slate-600 dark:text-[#8FB8B5] hover:text-[#007B68] dark:hover:text-[#00E5B4]"
            }`}
          >
            <Palette className="h-3.5 w-3.5" />
            <span>{t.aiModeImage}</span>
          </button>
        </div>
      </div>

      {/* Messages Area */}
      <div
        ref={scrollContainerRef}
        className="messages-scroll flex-1 min-h-0 px-4 py-4 space-y-3"
      >
        {messages.length === 0 && !isThinkingHere && !streamingHere ? (
          <div className="flex h-full flex-col items-center justify-center text-center space-y-4 py-10 px-4">
            <div className="aurora-gradient-btn flex h-20 w-20 items-center justify-center rounded-full text-white">
              {imageGenMode ? (
                <Palette className="h-10 w-10" />
              ) : (
                <Sparkles className="h-10 w-10" />
              )}
            </div>
            <h2 className="text-xl font-bold">
              {imageGenMode ? t.aiModeImage : t.aiWelcomeTitle}
            </h2>
            <p className="max-w-sm text-xs sm:text-sm text-slate-500 dark:text-[#8FB8B5] leading-relaxed">
              {imageGenMode
                ? attachment?.mimeType.startsWith("image/")
                  ? t.aiImageEditHint
                  : t.aiImagePromptPlaceholder
                : t.aiWelcomeSubtitle}
            </p>
            <div className="flex flex-wrap items-center justify-center gap-2 pt-2">
              {imageGenMode
                ? [
                    { label: t.aiStyleRealistic, suffix: t.aiStyleRealistic },
                    { label: t.aiStyleAnime, suffix: t.aiStyleAnime },
                    { label: t.aiStyle3d, suffix: t.aiStyle3d },
                    { label: t.aiStyleLogo, suffix: t.aiStyleLogo },
                  ].map((style) => (
                    <button
                      key={style.label}
                      onClick={() => {
                        playClick();
                        setInput((prev) =>
                          prev.trim()
                            ? `${prev.trim()}, ${style.suffix}`
                            : `${style.suffix}: `
                        );
                      }}
                      className="glass-card flex items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold hover:scale-105 transition"
                    >
                      <Palette className="h-3.5 w-3.5 text-[#007B68] dark:text-[#00E5B4]" />
                      <span>{style.label}</span>
                    </button>
                  ))
                : [
                    {
                      label: t.aiQuickSummarize,
                      action: () => setInput(`${t.aiQuickSummarize}: `),
                    },
                    {
                      label: t.aiQuickTranslate,
                      action: () => setInput(`${t.aiQuickTranslate}: `),
                    },
                    {
                      label: t.aiQuickWrite,
                      action: () => setInput(`${t.aiQuickWrite}: `),
                    },
                    {
                      label: t.aiQuickAnalyzeImage,
                      action: () => imageInputRef.current?.click(),
                    },
                    {
                      label: t.aiModeImage,
                      action: () => setImageGenMode(true),
                    },
                  ].map((chip) => (
                    <button
                      key={chip.label}
                      onClick={() => {
                        playClick();
                        chip.action();
                      }}
                      className="glass-card flex items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold hover:scale-105 transition"
                    >
                      <Sparkles className="h-3.5 w-3.5 text-[#007B68] dark:text-[#00E5B4]" />
                      <span>{chip.label}</span>
                    </button>
                  ))}
            </div>
          </div>
        ) : (
          messages.map((msg, idx) => {
            const isUser = msg.role === "user";
            const isLastAssistant = !isUser && idx === messages.length - 1;
            const timeStr = new Date(msg.createdAt).toLocaleTimeString([], {
              hour: "2-digit",
              minute: "2-digit",
            });
            return (
              <div
                key={msg.id}
                className={`flex flex-col ${isUser ? "items-end" : "items-start"}`}
              >
                <div
                  className={`max-w-[84%] sm:max-w-[70%] rounded-3xl px-4 py-3 ${
                    isUser
                      ? "aurora-gradient-btn text-white"
                      : "glass-card text-[#082022] dark:text-[#E6F7F4]"
                  }`}
                >
                  {!isUser && (
                    <div className="mb-1 flex items-center gap-1.5 text-[11px] font-bold text-[#007B68] dark:text-[#00E5B4]">
                      <Sparkles className="h-3.5 w-3.5" />
                      <span>{t.tabAi}</span>
                    </div>
                  )}
                  {msg.imageBase64 && (
                    <img
                      src={`data:${msg.attachmentMimeType || "image/jpeg"};base64,${msg.imageBase64}`}
                      alt={msg.attachmentName || t.aiAttachImage}
                      className="mb-2 max-h-64 w-full rounded-2xl object-cover"
                    />
                  )}
                  {!msg.imageBase64 && msg.attachmentName && isUser && (
                    <div className="mb-2 inline-flex items-center gap-1.5 rounded-full bg-white/20 px-3 py-1 text-xs font-semibold">
                      <FileText className="h-3.5 w-3.5" />
                      <span className="truncate max-w-[200px]">{msg.attachmentName}</span>
                    </div>
                  )}
                  {msg.text && (
                    <p className="text-sm whitespace-pre-wrap break-words leading-relaxed">
                      {msg.text}
                    </p>
                  )}
                  <div className="mt-1 text-end text-[10px] opacity-65">{timeStr}</div>
                </div>
                {!isUser && (msg.text || msg.imageBase64) && (
                  <div className="mt-1 flex items-center gap-1 px-1">
                    {msg.imageBase64 && (
                      <button
                        onClick={() =>
                          handleDownloadImage(
                            msg.imageBase64!,
                            msg.attachmentMimeType || "image/jpeg",
                            msg.attachmentName
                          )
                        }
                        className="flex h-8 w-8 items-center justify-center rounded-full bg-[#D0F7EE]/70 dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4] hover:scale-105 transition"
                        aria-label={t.aiSaveImage}
                        title={t.aiSaveImage}
                      >
                        <Download className="h-3.5 w-3.5" />
                      </button>
                    )}
                    {msg.text && (
                      <button
                        onClick={() => void handleCopy(msg.text)}
                        className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-[#D0F7EE]/70 dark:hover:bg-[#10242A] text-slate-500 dark:text-[#8FB8B5] transition"
                        aria-label={t.aiCopyReply}
                        title={t.aiCopyReply}
                      >
                        <Copy className="h-3.5 w-3.5" />
                      </button>
                    )}
                    {isLastAssistant && !storeState.thinking && !msg.imageBase64 && (
                      <button
                        onClick={() => aiChatStore.regenerateLastReply(lang)}
                        className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-[#D0F7EE]/70 dark:hover:bg-[#10242A] text-slate-500 dark:text-[#8FB8B5] transition"
                        aria-label={t.aiRegenerate}
                        title={t.aiRegenerate}
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                )}
              </div>
            );
          })
        )}

        {streamingHere && (
          <div className="flex justify-start">
            <div className="glass-card max-w-[84%] sm:max-w-[70%] rounded-3xl px-4 py-3 text-[#082022] dark:text-[#E6F7F4]">
              <div className="mb-1 flex items-center gap-1.5 text-[11px] font-bold text-[#007B68] dark:text-[#00E5B4]">
                <Sparkles className="h-3.5 w-3.5" />
                <span>{t.tabAi}</span>
              </div>
              <p className="text-sm whitespace-pre-wrap break-words leading-relaxed">
                {streamingHere}
              </p>
            </div>
          </div>
        )}

        {isThinkingHere && !streamingHere && (
          <div className="flex justify-start">
            {storeState.generatingImage ? (
              <div className="glass-card flex items-center gap-3.5 rounded-3xl px-5 py-4 max-w-xs">
                <div className="aurora-gradient-btn flex h-12 w-12 shrink-0 items-center justify-center rounded-full text-white">
                  <span className="h-5 w-5 animate-spin rounded-full border-2 border-white border-t-transparent" />
                </div>
                <div className="min-w-0">
                  <div className="text-xs font-bold text-[#007B68] dark:text-[#00E5B4]">
                    {t.aiGeneratingImage}
                  </div>
                  <div className="mt-0.5 text-[11px] text-slate-500 dark:text-[#8FB8B5]">
                    30–60s
                  </div>
                </div>
              </div>
            ) : (
              <div className="glass-card inline-flex items-center gap-2 rounded-full px-4 py-2.5 text-xs font-semibold text-slate-600 dark:text-[#8FB8B5]">
                <span className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-[#00997E] dark:border-[#00E5B4] border-t-transparent" />
                <span>{t.aiThinking}</span>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Real Error Banner */}
      {errorText && (
        <div className="mx-3 mb-2 flex items-start gap-2.5 rounded-2xl border border-red-300/70 dark:border-red-800 bg-red-50/90 dark:bg-red-950/50 px-3.5 py-2.5 text-xs text-red-900 dark:text-red-200 backdrop-blur-md">
          <AlertCircle className="h-4 w-4 shrink-0 mt-0.5 text-red-600 dark:text-red-400" />
          <div className="flex-1 min-w-0">
            <div className="font-bold">{t.aiErrorTitle}</div>
            <p className="mt-0.5 break-words leading-relaxed">{errorText}</p>
          </div>
          {storeState.lastFailed && (
            <button
              onClick={() => {
                const failed = storeState.lastFailed!;
                if (failed.isImageGen) {
                  void aiChatStore.generateImage({
                    rawPrompt: failed.prompt,
                    referenceImage: failed.attachment,
                    labelFallback: failed.labelFallback || t.aiGeneratedImageLabel,
                    isRetry: true,
                    targetSessionOverride: failed.sessionId,
                  });
                } else {
                  void aiChatStore.sendPrompt({
                    rawText: failed.prompt,
                    lang,
                    attachment: failed.attachment,
                    isRetry: true,
                    targetSessionOverride: failed.sessionId,
                  });
                }
              }}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-red-600/10 hover:bg-red-600/20 text-red-700 dark:text-red-300 transition"
              aria-label={t.aiRetry}
              title={t.aiRetry}
            >
              <RefreshCw className="h-4 w-4" />
            </button>
          )}
        </div>
      )}

      {/* Pending Attachment Preview */}
      {attachment && (
        <div className="glass-card mx-3 mb-1.5 flex items-center gap-3 rounded-2xl px-3 py-2">
          {attachment.mimeType.startsWith("image/") && attachment.base64Data ? (
            <img
              src={`data:${attachment.mimeType};base64,${attachment.base64Data}`}
              alt={attachment.name}
              className="h-11 w-11 rounded-xl object-cover shrink-0"
            />
          ) : (
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#D0F7EE] dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4]">
              <FileText className="h-5 w-5" />
            </div>
          )}
          <span className="min-w-0 flex-1 truncate text-xs font-semibold">
            {attachment.name}
          </span>
          <button
            onClick={() => setAttachment(null)}
            className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-slate-200/70 dark:hover:bg-[#10242A] transition"
            aria-label={t.close}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Futuristic Glass Composer */}
      <div className="glass-panel sticky bottom-0 z-20 shrink-0 composer-safe-bottom flex items-center gap-2 rounded-t-3xl border-t px-3 pt-2.5">
        <button
          onClick={() => imageInputRef.current?.click()}
          disabled={storeState.thinking}
          className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#D0F7EE]/70 dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4] hover:scale-105 transition disabled:opacity-40"
          aria-label={t.aiAttachImage}
          title={t.aiAttachImage}
        >
          <ImageIcon className="h-5 w-5" />
        </button>
        <button
          onClick={() => fileInputRef.current?.click()}
          disabled={storeState.thinking}
          className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#D0F7EE]/70 dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4] hover:scale-105 transition disabled:opacity-40"
          aria-label={t.aiAttachFile}
          title={t.aiAttachFile}
        >
          <Paperclip className="h-5 w-5" />
        </button>
        <button
          onClick={async () => {
            if (!navigator.clipboard || typeof navigator.clipboard.read !== "function") {
              onNotify?.(t.clipboardPasteHint);
              return;
            }
            try {
              const items = await navigator.clipboard.read();
              for (const item of items) {
                const imageType = item.types.find((tp) => tp.startsWith("image/"));
                if (imageType) {
                  const blob = await item.getType(imageType);
                  const ext = imageType.split("/")[1] || "png";
                  const file = new File([blob], `pasted_${Date.now()}.${ext}`, { type: imageType });
                  const att = await compressImageToAttachment(file);
                  if (att) {
                    setAttachment(att);
                    playClick();
                    onNotify?.(t.imagePasted);
                  } else {
                    onNotify?.(t.aiFileTooLarge);
                  }
                  return;
                }
              }
              onNotify?.(t.noImageInClipboard);
            } catch {
              onNotify?.(t.clipboardPasteHint);
            }
          }}
          disabled={storeState.thinking}
          className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#D0F7EE]/70 dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4] hover:scale-105 transition disabled:opacity-40"
          aria-label={t.pasteImage}
          title={t.pasteImage}
        >
          <ClipboardPaste className="h-5 w-5" />
        </button>
        <input
          value={input}
          onFocus={handleInputFocus}
          onChange={(e) => setInput(e.target.value)}
          onPaste={async (e) => {
            const items = e.clipboardData?.items;
            if (!items) return;
            for (let i = 0; i < items.length; i++) {
              if (items[i].type.startsWith("image/")) {
                const file = items[i].getAsFile();
                if (file) {
                  e.preventDefault();
                  const att = await compressImageToAttachment(file);
                  if (att) {
                    setAttachment(att);
                    playClick();
                    onNotify?.(t.imagePasted);
                  } else {
                    onNotify?.(t.aiFileTooLarge);
                  }
                  return;
                }
              }
            }
          }}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey) {
              e.preventDefault();
              handleSend();
            }
          }}
          placeholder={
            imageGenMode
              ? attachment?.mimeType.startsWith("image/")
                ? t.aiImageEditHint
                : t.aiImagePromptPlaceholder
              : attachment
              ? t.aiSendImageHint
              : t.aiInputHint
          }
          className="flex-1 min-w-0 rounded-full border border-[#007B68]/20 dark:border-[#00E5B4]/25 bg-white/80 dark:bg-[#050B0D]/60 px-4 py-2.5 text-sm outline-none focus:border-[#00997E] dark:focus:border-[#00E5B4]"
        />
        {!input.trim() && (!attachment || imageGenMode) ? (
          <button
            onClick={handleVoiceToggle}
            disabled={storeState.thinking}
            className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full transition hover:scale-105 disabled:opacity-40 ${
              listening
                ? "bg-red-600 text-white animate-pulse"
                : "bg-[#D0F7EE]/80 dark:bg-[#0A3A35] text-[#007B68] dark:text-[#00E5B4]"
            }`}
            aria-label={t.aiVoiceInput}
            title={listening ? t.aiVoiceListening : t.aiVoiceInput}
          >
            {listening ? <MicOff className="h-5 w-5" /> : <Mic className="h-5 w-5" />}
          </button>
        ) : (
          <button
            onClick={handleSend}
            disabled={storeState.thinking}
            className="aurora-gradient-btn flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-white hover:scale-105 disabled:opacity-40 transition"
            aria-label={imageGenMode ? t.aiModeImage : t.send}
          >
            {imageGenMode ? (
              <Palette className="h-5 w-5" />
            ) : (
              <Send className="h-5 w-5" />
            )}
          </button>
        )}
      </div>

      {/* History Drawer Modal */}
      {showHistory && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 backdrop-blur-sm p-4"
          onClick={() => setShowHistory(false)}
        >
          <div
            className="glass-card w-full max-w-md rounded-3xl p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">{t.aiHistoryTitle}</h3>
              <button
                onClick={() => setShowHistory(false)}
                className="flex h-9 w-9 items-center justify-center rounded-full hover:bg-slate-200/70 dark:hover:bg-[#10242A]"
                aria-label={t.close}
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {storeState.sessions.length === 0 ? (
              <p className="py-8 text-center text-sm text-slate-500 dark:text-[#8FB8B5]">
                {t.aiEmptyHistory}
              </p>
            ) : (
              <div className="max-h-80 space-y-2 overflow-y-auto">
                {storeState.sessions.map((s) => {
                  const selected = s.id === storeState.activeId;
                  return (
                    <div
                      key={s.id}
                      className={`flex items-center gap-2 rounded-2xl border p-2.5 transition ${
                        selected
                          ? "aurora-pill-active"
                          : "border-[#007B68]/15 dark:border-[#00E5B4]/20 hover:bg-[#D0F7EE]/30 dark:hover:bg-[#10242A]/60"
                      }`}
                    >
                      <button
                        onClick={() => {
                          aiChatStore.selectSession(s.id);
                          setShowHistory(false);
                        }}
                        className="flex-1 min-w-0 text-start"
                      >
                        <div className="truncate text-sm font-semibold">{s.title}</div>
                        <div className="text-[11px] text-slate-500 dark:text-[#8FB8B5]">
                          {new Date(s.updatedAt).toLocaleString()}
                        </div>
                      </button>
                      <button
                        onClick={() => aiChatStore.deleteSession(s.id)}
                        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-red-600 hover:bg-red-500/15 transition"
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
