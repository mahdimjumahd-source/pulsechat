import React, { useState } from "react";
import { signInWithPopup } from "firebase/auth";
import { Globe, Info, Lock, Mail, Moon, Sun, AlertTriangle } from "lucide-react";
import { auth, googleProvider, isFirebaseConfigured } from "../firebase";
import { LANGUAGES, type Strings } from "../i18n/translations";
import type { AppLanguageCode } from "../types";
import { CopyrightFooter, YouTubeButton } from "./Branding";

interface AuthViewProps {
  t: Strings;
  lang: AppLanguageCode;
  isDark: boolean;
  onSelectLang: (code: AppLanguageCode) => void;
  onToggleTheme: () => void;
}

export const AuthView: React.FC<AuthViewProps> = ({
  t,
  lang,
  isDark,
  onSelectLang,
  onToggleTheme,
}) => {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [langOpen, setLangOpen] = useState(false);

  async function handleGoogleSignIn() {
    if (!auth || !isFirebaseConfigured) {
      setInfoMsg(t.missingConfigBody);
      return;
    }
    setError(null);
    setLoading(true);
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : t.signInFailed;
      setError(msg);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#F5F8F7] dark:bg-[#0B1412] flex flex-col">
      <header className="flex items-center justify-end gap-2 p-4">
        <div className="relative">
          <button
            onClick={() => setLangOpen((o) => !o)}
            className="flex items-center gap-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] px-3 py-2 text-sm hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
            aria-label={t.languageLabel}
          >
            <Globe className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
            <span>{LANGUAGES.find((l) => l.code === lang)?.nativeName}</span>
          </button>
          {langOpen && (
            <div className="absolute end-0 mt-2 w-44 rounded-2xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] shadow-lg py-1 z-30">
              {LANGUAGES.map((l) => (
                <button
                  key={l.code}
                  onClick={() => {
                    onSelectLang(l.code);
                    setLangOpen(false);
                  }}
                  className={`flex w-full items-center gap-2 px-4 py-2 text-sm hover:bg-slate-100 dark:hover:bg-[#1B2E29] ${
                    l.code === lang ? "font-bold text-[#096E5E] dark:text-[#43CFAF]" : ""
                  }`}
                >
                  <span>{l.flag}</span>
                  <span>{l.nativeName}</span>
                </button>
              ))}
            </div>
          )}
        </div>
        <button
          onClick={onToggleTheme}
          className="rounded-xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] p-2.5 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
          aria-label={t.themeLabel}
        >
          {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
        </button>
      </header>

      <main className="flex flex-1 items-center justify-center px-4 pb-12">
        <div className="w-full max-w-md space-y-6">
          {/* Hero Card */}
          <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-[#096E5E] to-[#05352C] p-7 text-white shadow-xl">
            <div className="absolute -end-10 -top-10 h-36 w-36 rounded-full bg-white/10" />
            <div className="absolute -bottom-8 -start-8 h-28 w-28 rounded-full bg-[#43CFAF]/20" />
            <div className="relative flex items-center gap-3.5">
              <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white/15 backdrop-blur">
                <svg viewBox="0 0 24 24" className="h-7 w-7 fill-white">
                  <path d="M12 3C6.48 3 2 6.92 2 11.75c0 2.66 1.38 5.04 3.55 6.64L4.5 22l4.23-1.85c1.04.24 2.13.36 3.27.36 5.52 0 10-3.92 10-8.76S17.52 3 12 3zm-4.5 9.5 2.1-3.1 2.2 4.3 2-3.2 1.8 2h2.4v1.5h-3.1l-.9-1-2.1 3.3-2.2-4.3-1.2 1.9H6v-1.4h1.5z" />
                </svg>
              </div>
              <div>
                <h1 className="text-2xl font-bold tracking-tight">{t.appName}</h1>
                <p className="text-sm text-emerald-100/90">{t.tagline}</p>
              </div>
            </div>
          </div>

          {!isFirebaseConfigured && (
            <div className="rounded-2xl border border-amber-300 bg-amber-50 dark:bg-amber-950/40 dark:border-amber-700 p-4 text-sm text-amber-900 dark:text-amber-200 flex gap-3">
              <AlertTriangle className="h-5 w-5 shrink-0 mt-0.5" />
              <div>
                <div className="font-semibold mb-1">{t.missingConfigTitle}</div>
                <p className="text-xs leading-relaxed opacity-90">{t.missingConfigBody}</p>
              </div>
            </div>
          )}

          {/* Sign-In Card */}
          <div className="rounded-3xl bg-white dark:bg-[#12201C] p-6 shadow-sm border border-slate-200/70 dark:border-slate-800 space-y-4">
            <div className="flex flex-col items-center text-center gap-2">
              <div className="flex h-12 w-12 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
                <Lock className="h-5 w-5" />
              </div>
              <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                {t.authSubtitle}
              </p>
            </div>

            <button
              onClick={handleGoogleSignIn}
              disabled={loading}
              className="flex w-full items-center justify-center gap-2.5 rounded-full bg-[#096E5E] hover:bg-[#075347] dark:bg-[#43CFAF] dark:text-[#00382E] text-white font-semibold py-3.5 px-5 shadow-sm transition disabled:opacity-60"
            >
              <svg viewBox="0 0 24 24" className="h-5 w-5 fill-current">
                <path d="M21.35 11.1H12v2.9h5.35c-.24 1.38-1.64 4.04-5.35 4.04-3.22 0-5.85-2.66-5.85-5.95s2.63-5.95 5.85-5.95c1.83 0 3.06.78 3.76 1.45l2.56-2.46C16.69 3.68 14.55 2.75 12 2.75 6.9 2.75 2.75 6.9 2.75 12S6.9 21.25 12 21.25c5.34 0 8.88-3.75 8.88-9.03 0-.61-.07-1.08-.15-1.12z" />
              </svg>
              <span>{loading ? t.signingIn : t.continueWithGoogle}</span>
            </button>

            <button
              onClick={() => setInfoMsg(t.facebookUnavailableMessage)}
              className="flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 dark:border-slate-700 py-3 px-4 text-sm font-medium hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <Globe className="h-4 w-4 text-slate-500" />
              <span>{t.continueWithFacebook}</span>
            </button>

            <button
              onClick={() => setInfoMsg(t.emailUnavailableMessage)}
              className="flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 dark:border-slate-700 py-3 px-4 text-sm font-medium hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <Mail className="h-4 w-4 text-slate-500" />
              <span>{t.emailPasswordOption}</span>
            </button>

            {error && (
              <div className="rounded-xl bg-red-50 dark:bg-red-950/50 border border-red-200 dark:border-red-800 px-3 py-2 text-xs text-red-700 dark:text-red-300">
                {error}
              </div>
            )}

            <div className="flex items-center gap-2 rounded-xl bg-[#EBF1EF] dark:bg-[#1B2E29] px-3 py-2.5 text-xs text-slate-600 dark:text-slate-300">
              <Info className="h-4 w-4 shrink-0 text-[#096E5E] dark:text-[#43CFAF]" />
              <span>{t.authRequiredNotice}</span>
            </div>
          </div>

          <YouTubeButton t={t} fullWidth />
        </div>
      </main>

      <CopyrightFooter t={t} />

      {infoMsg && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm rounded-3xl bg-white dark:bg-[#12201C] p-6 space-y-4 shadow-xl">
            <h3 className="text-lg font-bold">{t.providerUnavailableTitle}</h3>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">{infoMsg}</p>
            <div className="flex justify-end">
              <button
                onClick={() => setInfoMsg(null)}
                className="rounded-xl bg-[#096E5E] text-white px-5 py-2 text-sm font-semibold"
              >
                {t.ok}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
