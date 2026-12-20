import React, { useEffect, useState } from "react";
import { ArrowRight, Code2, ExternalLink, Info, MessageCircle, X } from "lucide-react";
import { YOUTUBE_CHANNEL_URL, type Strings } from "../i18n/translations";

export const YouTubeIcon: React.FC<{ className?: string }> = ({ className = "h-5 w-5" }) => (
  <svg viewBox="0 0 24 24" className={className} aria-hidden="true">
    <path
      fill="currentColor"
      d="M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z"
    />
  </svg>
);

export const YouTubeButton: React.FC<{
  t: Strings;
  fullWidth?: boolean;
  compact?: boolean;
  className?: string;
}> = ({ t, fullWidth = false, compact = false, className = "" }) => (
  <a
    href={YOUTUBE_CHANNEL_URL}
    target="_blank"
    rel="noopener noreferrer"
    className={`inline-flex items-center justify-center gap-2 rounded-full bg-[#FF0000] hover:bg-[#D90000] text-white font-semibold shadow-sm transition ${
      fullWidth ? "w-full" : ""
    } ${compact ? "px-4 py-2 text-xs" : "px-5 py-3 text-sm"} ${className}`}
  >
    <YouTubeIcon className={compact ? "h-4 w-4 shrink-0" : "h-5 w-5 shrink-0"} />
    <span>{t.myYouTubeButton}</span>
    <ExternalLink className={compact ? "h-3.5 w-3.5 opacity-85" : "h-4 w-4 opacity-85"} />
  </a>
);

export const CopyrightFooter: React.FC<{ t: Strings; compact?: boolean }> = ({
  t,
  compact = false,
}) => (
  <footer
    className={`text-center text-slate-500 dark:text-slate-400 ${
      compact ? "border-t border-slate-200 dark:border-slate-800 px-3 py-2 text-[10px] space-y-0.5" : "px-4 py-5 text-xs space-y-1.5"
    }`}
  >
    <p className="font-medium text-slate-600 dark:text-slate-300">{t.footerCopyright}</p>
    <p>
      {t.madeByShort} •{" "}
      <a
        href={YOUTUBE_CHANNEL_URL}
        target="_blank"
        rel="noopener noreferrer"
        className="inline-flex items-center gap-1 font-semibold text-[#FF0000] hover:underline"
      >
        <YouTubeIcon className="h-3.5 w-3.5" />
        <span>YouTube (@mhdy_m7006)</span>
      </a>
    </p>
  </footer>
);

export const PulseChatLogoBadge: React.FC<{ size?: "md" | "lg" }> = ({ size = "md" }) => (
  <div
    className={`flex items-center justify-center rounded-3xl bg-gradient-to-br from-[#096E5E] to-[#05352C] text-white shadow-xl ${
      size === "lg" ? "h-24 w-24" : "h-16 w-16"
    }`}
  >
    <MessageCircle className={size === "lg" ? "h-12 w-12" : "h-8 w-8"} />
  </div>
);

export const AboutModal: React.FC<{ t: Strings; onClose: () => void }> = ({ t, onClose }) => {
  const [view, setView] = useState<"about" | "developer">("about");

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4">
      <div className="w-full max-w-md overflow-hidden rounded-3xl bg-white dark:bg-[#12201C] shadow-2xl border border-slate-200/70 dark:border-slate-800">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 px-5 py-4">
          <div className="flex items-center gap-2 font-bold text-base">
            {view === "developer" ? (
              <button
                onClick={() => setView("about")}
                className="rounded-xl p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
                aria-label={t.aboutTitle}
              >
                <ArrowRight className="h-4 w-4 ltr:rotate-180" />
              </button>
            ) : (
              <Info className="h-5 w-5 text-[#096E5E] dark:text-[#43CFAF]" />
            )}
            <span>{view === "about" ? t.aboutTitle : t.developerTitle}</span>
          </div>
          <button
            onClick={onClose}
            className="rounded-xl p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
            aria-label={t.close}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Body */}
        {view === "about" ? (
          <div className="p-6 flex flex-col items-center text-center space-y-4">
            <PulseChatLogoBadge size="md" />
            <div>
              <h2 className="text-2xl font-bold tracking-tight">{t.appName}</h2>
              <p className="mt-1 text-xs font-semibold text-[#096E5E] dark:text-[#43CFAF]">
                {t.madeByLabel}
              </p>
            </div>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
              {t.aboutDescription}
            </p>
            <div className="w-full rounded-2xl bg-[#F5F8F7] dark:bg-[#0B1412] px-4 py-3 text-xs font-medium text-slate-600 dark:text-slate-300">
              {t.copyrightFull}
            </div>

            <YouTubeButton t={t} fullWidth />

            <button
              onClick={() => setView("developer")}
              className="flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 dark:border-slate-700 py-2.5 text-sm font-semibold hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <Code2 className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
              <span>{t.developerTitle}: {t.developerName}</span>
            </button>
          </div>
        ) : (
          <div className="p-6 flex flex-col items-center text-center space-y-4">
            <div className="flex h-20 w-20 items-center justify-center rounded-full bg-gradient-to-br from-[#096E5E] to-[#43CFAF] text-white text-3xl font-bold shadow-lg">
              M
            </div>
            <div>
              <h2 className="text-2xl font-bold">{t.developerName}</h2>
              <p className="mt-1.5 text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                {t.developerBio}
              </p>
            </div>
            <YouTubeButton t={t} fullWidth />
            <a
              href={YOUTUBE_CHANNEL_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="text-xs text-slate-500 hover:underline break-all"
            >
              {YOUTUBE_CHANNEL_URL}
            </a>
            <div className="w-full rounded-2xl bg-[#F5F8F7] dark:bg-[#0B1412] px-4 py-2.5 text-xs text-slate-500">
              {t.copyrightFull}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export const SplashScreen: React.FC<{ t: Strings; onFinish: () => void }> = ({
  t,
  onFinish,
}) => {
  useEffect(() => {
    const id = window.setTimeout(onFinish, 2400);
    return () => window.clearTimeout(id);
  }, [onFinish]);

  return (
    <div className="fixed inset-0 z-[100] flex flex-col items-center justify-between bg-gradient-to-br from-[#096E5E] via-[#075347] to-[#042A23] text-white p-8">
      <div />
      <div className="flex flex-col items-center text-center space-y-4">
        <div className="flex h-24 w-24 items-center justify-center rounded-3xl bg-white/15 backdrop-blur shadow-2xl border border-white/25">
          <MessageCircle className="h-12 w-12 text-white" />
        </div>
        <h1 className="text-3xl font-bold tracking-tight">{t.appName}</h1>
        <p className="text-sm text-emerald-100/90">{t.madeByShort}</p>
      </div>

      <div className="flex flex-col items-center gap-3">
        <button
          onClick={onFinish}
          className="rounded-full bg-white/15 hover:bg-white/25 border border-white/20 px-6 py-2.5 text-xs font-semibold text-white transition"
        >
          {t.skipSplash}
        </button>
        <p className="text-[11px] text-emerald-100/75">{t.footerCopyright}</p>
      </div>
    </div>
  );
};
