import React, { useEffect, useRef, useState } from "react";
import QRCode from "qrcode";
import {
  BellRing,
  Copy,
  Download,
  Info,
  LogOut,
  Pencil,
  PhoneCall,
  Play,
  Share2,
  Square,
  Vibrate,
  Volume2,
  VolumeX,
  Wallpaper,
} from "lucide-react";
import type { AppLanguageCode, ThemeMode, UserPrivate } from "../types";
import { LANGUAGES, type Strings } from "../i18n/translations";
import { inviteLinkFor } from "../services/chatService";
import {
  NOTIFICATION_TONES,
  RINGTONE_OPTIONS,
  previewNotificationTone,
  previewRingtone,
  stopPreview,
  type NotificationTone,
  type RingtoneOption,
  type SoundPreferences,
} from "../services/soundEffects";
import { Avatar } from "./Avatar";
import { YouTubeButton } from "./Branding";

interface ProfileViewProps {
  t: Strings;
  user: UserPrivate | null;
  lang: AppLanguageCode;
  themeMode: ThemeMode;
  soundPrefs: SoundPreferences;
  onToggleSoundMuted: () => void;
  onToggleVibration: () => void;
  onSelectNotificationTone: (tone: NotificationTone) => void;
  onSelectRingtone: (ringtone: RingtoneOption) => void;
  onSelectLang: (code: AppLanguageCode) => void;
  onSelectTheme: (mode: ThemeMode) => void;
  onUpdateName: (name: string) => void;
  onOpenWallpaper: () => void;
  onOpenAbout: () => void;
  onNotify: (msg: string) => void;
  onSignOut: () => void;
}

export const ProfileView: React.FC<ProfileViewProps> = ({
  t,
  user,
  lang,
  themeMode,
  soundPrefs,
  onToggleSoundMuted,
  onToggleVibration,
  onSelectNotificationTone,
  onSelectRingtone,
  onSelectLang,
  onSelectTheme,
  onUpdateName,
  onOpenWallpaper,
  onOpenAbout,
  onNotify,
  onSignOut,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [editing, setEditing] = useState(false);
  const [nameDraft, setNameDraft] = useState(user?.displayName || "");

  const accountId = user?.accountId || "";

  useEffect(() => {
    setNameDraft(user?.displayName || "");
  }, [user?.displayName]);

  useEffect(() => {
    if (!accountId || !canvasRef.current) return;
    QRCode.toCanvas(canvasRef.current, inviteLinkFor(accountId), {
      width: 200,
      margin: 1,
      color: { dark: "#096E5E", light: "#FFFFFF" },
    }).catch(() => {});
  }, [accountId]);

  function handleSaveQr() {
    if (!canvasRef.current) return;
    const link = document.createElement("a");
    link.download = `PulseChat_${accountId}.png`;
    link.href = canvasRef.current.toDataURL("image/png");
    link.click();
  }

  async function handleShareQr() {
    const url = inviteLinkFor(accountId);
    if (navigator.share) {
      try {
        await navigator.share({ title: "PulseChat", text: `PulseChat ID: ${accountId}`, url });
        return;
      } catch {}
    }
    await navigator.clipboard.writeText(url);
    onNotify(t.inviteLinkCopied);
  }

  return (
    <div className="space-y-4 p-4 max-w-lg mx-auto">
      <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-6 flex flex-col items-center text-center gap-2">
        <Avatar name={user?.displayName || "?"} photoUrl={user?.photoUrl} size={84} online />
        {editing ? (
          <div className="flex items-center gap-2 mt-2">
            <input
              value={nameDraft}
              onChange={(e) => setNameDraft(e.target.value)}
              className="rounded-full border border-slate-300 dark:border-slate-700 bg-transparent px-4 py-1.5 text-sm outline-none focus:border-[#096E5E]"
            />
            <button
              onClick={() => {
                if (nameDraft.trim()) onUpdateName(nameDraft.trim());
                setEditing(false);
              }}
              className="rounded-full bg-[#096E5E] text-white px-4 py-1.5 text-sm font-medium"
            >
              {t.save}
            </button>
          </div>
        ) : (
          <div className="flex items-center gap-2 mt-2">
            <h2 className="text-xl font-bold">{user?.displayName || "..."}</h2>
            <button
              onClick={() => setEditing(true)}
              className="p-1.5 rounded-full hover:bg-slate-100 dark:hover:bg-[#1B2E29] text-[#096E5E] dark:text-[#43CFAF]"
              aria-label={t.editDisplayName}
            >
              <Pencil className="h-4 w-4" />
            </button>
          </div>
        )}
        {user?.email && <p className="text-xs text-slate-500">{user.email}</p>}
        <div className="flex items-center gap-2 mt-1">
          <span className="rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF] px-3 py-1 text-xs font-bold">
            {t.accountIdLabel}: {accountId || "..."}
          </span>
          <span className="rounded-full bg-emerald-500/15 text-emerald-700 dark:text-emerald-300 px-3 py-1 text-xs font-medium">
            {t.online}
          </span>
        </div>
      </div>

      {accountId && (
        <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-5 flex flex-col items-center gap-4">
          <h3 className="font-semibold">{t.myQrTitle}</h3>
          <div className="rounded-2xl bg-white p-3 shadow-sm">
            <canvas ref={canvasRef} />
          </div>
          <div className="flex w-full gap-2">
            <button
              onClick={handleShareQr}
              className="flex flex-1 items-center justify-center gap-1.5 rounded-full border border-slate-200 dark:border-slate-700 py-2.5 text-xs font-semibold hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <Share2 className="h-4 w-4" />
              <span>{t.shareQr}</span>
            </button>
            <button
              onClick={handleSaveQr}
              className="flex flex-1 items-center justify-center gap-1.5 rounded-full border border-slate-200 dark:border-slate-700 py-2.5 text-xs font-semibold hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <Download className="h-4 w-4" />
              <span>{t.saveQr}</span>
            </button>
          </div>
          <button
            onClick={async () => {
              await navigator.clipboard.writeText(inviteLinkFor(accountId));
              onNotify(t.inviteLinkCopied);
            }}
            className="flex w-full items-center justify-center gap-2 rounded-full bg-[#096E5E] text-white py-2.5 text-sm font-semibold hover:bg-[#075347] transition shadow-sm"
          >
            <Copy className="h-4 w-4" />
            <span>{t.copyInviteLink}</span>
          </button>
        </div>
      )}

      <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-4 space-y-2.5">
        <div className="text-sm font-semibold">{t.languageLabel}</div>
        <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
          {LANGUAGES.map((l) => (
            <button
              key={l.code}
              onClick={() => onSelectLang(l.code)}
              className={`rounded-full border px-3 py-2 text-xs font-medium flex items-center justify-center gap-1.5 transition ${
                l.code === lang
                  ? "border-[#096E5E] bg-[#D4F2EA] text-[#096E5E] dark:bg-[#144239] dark:text-[#43CFAF]"
                  : "border-slate-200 dark:border-slate-700 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
              }`}
            >
              <span>{l.flag}</span>
              <span>{l.nativeName}</span>
            </button>
          ))}
        </div>
      </div>

      <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-4 space-y-2.5">
        <div className="text-sm font-semibold">{t.themeLabel}</div>
        <div className="grid grid-cols-3 gap-2">
          {(["system", "light", "dark"] as ThemeMode[]).map((mode) => (
            <button
              key={mode}
              onClick={() => onSelectTheme(mode)}
              className={`rounded-full border py-2 text-xs font-medium transition ${
                mode === themeMode
                  ? "border-[#096E5E] bg-[#D4F2EA] text-[#096E5E] dark:bg-[#144239] dark:text-[#43CFAF]"
                  : "border-slate-200 dark:border-slate-700 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
              }`}
            >
              {mode === "system" ? t.themeSystem : mode === "light" ? t.themeLight : t.themeDark}
            </button>
          ))}
        </div>
      </div>

      <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-4 space-y-3.5">
        <div className="text-sm font-semibold flex items-center gap-2">
          <Volume2 className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
          <span>{t.soundSettingsTitle}</span>
        </div>

        <button
          onClick={onToggleSoundMuted}
          className="flex w-full items-center justify-between rounded-2xl border border-slate-200 dark:border-slate-700 px-3.5 py-2.5 text-xs font-medium hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
        >
          <span className="flex items-center gap-2">
            {soundPrefs.muted ? (
              <VolumeX className="h-4 w-4 text-red-500" />
            ) : (
              <Volume2 className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
            )}
            <span>{t.muteSoundEffects}</span>
          </span>
          <span
            className={`inline-flex h-6 w-11 items-center rounded-full p-0.5 transition ${
              soundPrefs.muted ? "bg-[#096E5E] justify-end" : "bg-slate-300 dark:bg-slate-600 justify-start"
            }`}
          >
            <span className="h-5 w-5 rounded-full bg-white shadow-sm" />
          </span>
        </button>

        <button
          onClick={onToggleVibration}
          className="flex w-full items-center justify-between rounded-2xl border border-slate-200 dark:border-slate-700 px-3.5 py-2.5 text-xs font-medium hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
        >
          <span className="flex items-center gap-2">
            <Vibrate className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
            <span>{t.enableVibration}</span>
          </span>
          <span
            className={`inline-flex h-6 w-11 items-center rounded-full p-0.5 transition ${
              soundPrefs.vibrationEnabled ? "bg-[#096E5E] justify-end" : "bg-slate-300 dark:bg-slate-600 justify-start"
            }`}
          >
            <span className="h-5 w-5 rounded-full bg-white shadow-sm" />
          </span>
        </button>

        <div className="space-y-1.5">
          <div className="flex items-center gap-1.5 text-xs font-semibold text-slate-600 dark:text-slate-300">
            <BellRing className="h-3.5 w-3.5" />
            <span>{t.notificationToneLabel}</span>
          </div>
          <div className="grid grid-cols-2 gap-1.5">
            {NOTIFICATION_TONES.map((tone) => {
              const label =
                tone === "horizon"
                  ? t.toneHorizon
                  : tone === "crystal"
                  ? t.toneCrystal
                  : tone === "breeze"
                  ? t.toneBreeze
                  : t.tonePulse;
              const selected = soundPrefs.notificationTone === tone;
              return (
                <button
                  key={tone}
                  onClick={() => {
                    onSelectNotificationTone(tone);
                    previewNotificationTone(tone);
                  }}
                  className={`flex items-center justify-center gap-1 rounded-full border px-3 py-2 text-xs font-medium transition ${
                    selected
                      ? "border-[#096E5E] bg-[#D4F2EA] text-[#096E5E] dark:bg-[#144239] dark:text-[#43CFAF]"
                      : "border-slate-200 dark:border-slate-700 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
                  }`}
                >
                  <Play className="h-3 w-3 shrink-0" />
                  <span className="truncate">{label}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="space-y-1.5">
          <div className="flex items-center justify-between text-xs font-semibold text-slate-600 dark:text-slate-300">
            <span className="flex items-center gap-1.5">
              <PhoneCall className="h-3.5 w-3.5" />
              <span>{t.ringtoneLabel}</span>
            </span>
            <button
              onClick={stopPreview}
              className="inline-flex items-center gap-1 rounded-full px-2 py-1 text-[11px] text-[#096E5E] dark:text-[#43CFAF] hover:bg-[#D4F2EA]/50 dark:hover:bg-[#144239]/50"
            >
              <Square className="h-3 w-3" />
              <span>{t.stopPreview}</span>
            </button>
          </div>
          <div className="flex flex-wrap gap-1.5">
            {RINGTONE_OPTIONS.map((ring) => {
              const label =
                ring === "horizon_ring"
                  ? t.ringHorizon
                  : ring === "aurora_ring"
                  ? t.ringAurora
                  : t.ringModern;
              const selected = soundPrefs.ringtone === ring;
              return (
                <button
                  key={ring}
                  onClick={() => {
                    onSelectRingtone(ring);
                    previewRingtone(ring);
                  }}
                  className={`flex items-center justify-center gap-1 rounded-full border px-3 py-2 text-xs font-medium transition ${
                    selected
                      ? "border-[#096E5E] bg-[#D4F2EA] text-[#096E5E] dark:bg-[#144239] dark:text-[#43CFAF]"
                      : "border-slate-200 dark:border-slate-700 hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
                  }`}
                >
                  <Play className="h-3 w-3 shrink-0" />
                  <span>{label}</span>
                </button>
              );
            })}
          </div>
        </div>
      </div>

      <p className="text-xs text-slate-500 px-2">{t.notificationsNote}</p>

      <div className="rounded-3xl bg-white dark:bg-[#12201C] border border-slate-200/70 dark:border-slate-800 p-4 space-y-3">
        <button
          onClick={onOpenWallpaper}
          className="flex w-full items-center justify-center gap-2 rounded-full border border-[#096E5E]/35 bg-[#D4F2EA]/40 dark:bg-[#144239]/50 text-[#096E5E] dark:text-[#43CFAF] py-2.5 text-sm font-semibold hover:bg-[#D4F2EA]/75 dark:hover:bg-[#144239] transition"
        >
          <Wallpaper className="h-4 w-4" />
          <span>{t.chatWallpaperTitle}</span>
        </button>
        <button
          onClick={onOpenAbout}
          className="flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 dark:border-slate-700 py-2.5 text-sm font-semibold hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
        >
          <Info className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
          <span>{t.aboutTitle}</span>
        </button>
        <YouTubeButton t={t} fullWidth />
      </div>

      <button
        onClick={onSignOut}
        className="flex w-full items-center justify-center gap-2 rounded-full bg-red-500/10 text-red-600 dark:text-red-400 py-3 font-semibold text-sm hover:bg-red-500/20 transition"
      >
        <LogOut className="h-4 w-4" />
        <span>{t.signOut}</span>
      </button>
    </div>
  );
};
