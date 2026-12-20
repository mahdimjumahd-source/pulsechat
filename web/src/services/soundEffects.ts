export type NotificationTone = "horizon" | "crystal" | "breeze" | "pulse";
export type RingtoneOption = "horizon_ring" | "aurora_ring" | "modern_ring";

const KEY_MUTED = "pulsechat_sound_muted";
const KEY_VIBRATION = "pulsechat_vibration";
const KEY_NOTIF_TONE = "pulsechat_notif_tone";
const KEY_RINGTONE = "pulsechat_ringtone";

export const NOTIFICATION_TONES: NotificationTone[] = ["horizon", "crystal", "breeze", "pulse"];
export const RINGTONE_OPTIONS: RingtoneOption[] = ["horizon_ring", "aurora_ring", "modern_ring"];

export interface SoundPreferences {
  muted: boolean;
  vibrationEnabled: boolean;
  notificationTone: NotificationTone;
  ringtone: RingtoneOption;
}

export function loadSoundPreferences(): SoundPreferences {
  try {
    const muted = localStorage.getItem(KEY_MUTED) === "true";
    const vibRaw = localStorage.getItem(KEY_VIBRATION);
    const vibrationEnabled = vibRaw === null ? true : vibRaw === "true";
    const toneRaw = localStorage.getItem(KEY_NOTIF_TONE) as NotificationTone | null;
    const notificationTone: NotificationTone =
      toneRaw && NOTIFICATION_TONES.includes(toneRaw) ? toneRaw : "horizon";
    const ringRaw = localStorage.getItem(KEY_RINGTONE) as RingtoneOption | null;
    const ringtone: RingtoneOption =
      ringRaw && RINGTONE_OPTIONS.includes(ringRaw) ? ringRaw : "horizon_ring";
    return { muted, vibrationEnabled, notificationTone, ringtone };
  } catch {
    return {
      muted: false,
      vibrationEnabled: true,
      notificationTone: "horizon",
      ringtone: "horizon_ring",
    };
  }
}

export function saveSoundMuted(muted: boolean) {
  try {
    localStorage.setItem(KEY_MUTED, String(muted));
  } catch {}
}

export function saveVibrationEnabled(enabled: boolean) {
  try {
    localStorage.setItem(KEY_VIBRATION, String(enabled));
  } catch {}
}

export function saveNotificationTone(tone: NotificationTone) {
  try {
    localStorage.setItem(KEY_NOTIF_TONE, tone);
  } catch {}
}

export function saveRingtone(ringtone: RingtoneOption) {
  try {
    localStorage.setItem(KEY_RINGTONE, ringtone);
  } catch {}
}

let audioCtx: AudioContext | null = null;
let ringIntervalId: number | null = null;
let previewTimeoutId: number | null = null;
let vibIntervalId: number | null = null;

function getAudioContext(): AudioContext | null {
  if (typeof window === "undefined") return null;
  const Ctx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctx) return null;
  if (!audioCtx) {
    audioCtx = new Ctx();
  }
  if (audioCtx.state === "suspended") {
    audioCtx.resume().catch(() => {});
  }
  return audioCtx;
}

interface NoteSpec {
  freq: number;
  start: number;
  dur: number;
  gain: number;
  type?: OscillatorType;
  harmonic?: number;
}

function playNotes(notes: NoteSpec[]) {
  const ctx = getAudioContext();
  if (!ctx) return;
  const now = ctx.currentTime;

  for (const n of notes) {
    const osc = ctx.createOscillator();
    const amp = ctx.createGain();
    osc.type = n.type || "sine";
    osc.frequency.setValueAtTime(n.freq, now + n.start);

    const attack = Math.min(0.015, n.dur * 0.25);
    amp.gain.setValueAtTime(0.0001, now + n.start);
    amp.gain.linearRampToValueAtTime(n.gain, now + n.start + attack);
    amp.gain.exponentialRampToValueAtTime(0.0001, now + n.start + n.dur);

    osc.connect(amp);
    amp.connect(ctx.destination);
    osc.start(now + n.start);
    osc.stop(now + n.start + n.dur + 0.02);

    if (n.harmonic) {
      const hOsc = ctx.createOscillator();
      const hAmp = ctx.createGain();
      hOsc.type = "triangle";
      hOsc.frequency.setValueAtTime(n.freq * n.harmonic, now + n.start);
      hAmp.gain.setValueAtTime(0.0001, now + n.start);
      hAmp.gain.linearRampToValueAtTime(n.gain * 0.22, now + n.start + attack);
      hAmp.gain.exponentialRampToValueAtTime(0.0001, now + n.start + n.dur * 0.75);
      hOsc.connect(hAmp);
      hAmp.connect(ctx.destination);
      hOsc.start(now + n.start);
      hOsc.stop(now + n.start + n.dur + 0.02);
    }
  }
}

function playTonePattern(tone: NotificationTone) {
  switch (tone) {
    case "horizon":
      // Warm ascending major-9th arpeggio inspired by modern Samsung chimes
      playNotes([
        { freq: 523.25, start: 0.0, dur: 0.42, gain: 0.14, harmonic: 2 },
        { freq: 659.25, start: 0.09, dur: 0.45, gain: 0.13, harmonic: 2 },
        { freq: 783.99, start: 0.18, dur: 0.5, gain: 0.12, harmonic: 2 },
        { freq: 1174.66, start: 0.27, dur: 0.65, gain: 0.1, harmonic: 1.5 },
      ]);
      break;
    case "crystal":
      playNotes([
        { freq: 880.0, start: 0.0, dur: 0.34, gain: 0.13, harmonic: 2 },
        { freq: 1108.73, start: 0.08, dur: 0.42, gain: 0.12, harmonic: 2 },
        { freq: 1318.51, start: 0.16, dur: 0.55, gain: 0.11, harmonic: 2 },
      ]);
      break;
    case "breeze":
      playNotes([
        { freq: 392.0, start: 0.0, dur: 0.4, gain: 0.13 },
        { freq: 493.88, start: 0.11, dur: 0.44, gain: 0.12 },
        { freq: 587.33, start: 0.22, dur: 0.52, gain: 0.12, harmonic: 2 },
      ]);
      break;
    case "pulse":
      playNotes([
        { freq: 659.25, start: 0.0, dur: 0.22, gain: 0.14 },
        { freq: 987.77, start: 0.11, dur: 0.35, gain: 0.13, harmonic: 2 },
      ]);
      break;
  }
}

function playRingtoneCycle(ringtone: RingtoneOption) {
  switch (ringtone) {
    case "horizon_ring":
      // Warm Over-the-Horizon inspired motif
      playNotes([
        { freq: 392.0, start: 0.0, dur: 0.35, gain: 0.13, harmonic: 2 },
        { freq: 493.88, start: 0.18, dur: 0.35, gain: 0.13, harmonic: 2 },
        { freq: 587.33, start: 0.36, dur: 0.4, gain: 0.14, harmonic: 2 },
        { freq: 783.99, start: 0.54, dur: 0.6, gain: 0.14, harmonic: 1.5 },
        { freq: 659.25, start: 0.92, dur: 0.35, gain: 0.12, harmonic: 2 },
        { freq: 587.33, start: 1.12, dur: 0.55, gain: 0.12, harmonic: 2 },
      ]);
      break;
    case "aurora_ring":
      playNotes([
        { freq: 523.25, start: 0.0, dur: 0.4, gain: 0.13, harmonic: 2 },
        { freq: 659.25, start: 0.16, dur: 0.42, gain: 0.13, harmonic: 2 },
        { freq: 783.99, start: 0.32, dur: 0.45, gain: 0.13, harmonic: 2 },
        { freq: 987.77, start: 0.5, dur: 0.62, gain: 0.13, harmonic: 1.5 },
        { freq: 783.99, start: 0.95, dur: 0.45, gain: 0.11, harmonic: 2 },
      ]);
      break;
    case "modern_ring":
      playNotes([
        { freq: 587.33, start: 0.0, dur: 0.18, gain: 0.14, type: "triangle" },
        { freq: 880.0, start: 0.2, dur: 0.22, gain: 0.14, type: "triangle" },
        { freq: 1174.66, start: 0.45, dur: 0.36, gain: 0.12, harmonic: 2 },
        { freq: 880.0, start: 0.88, dur: 0.25, gain: 0.11, type: "triangle" },
      ]);
      break;
  }
}

export function vibrateShort() {
  const { vibrationEnabled } = loadSoundPreferences();
  if (!vibrationEnabled || typeof navigator === "undefined" || typeof navigator.vibrate !== "function") {
    return;
  }
  try {
    navigator.vibrate([45, 35, 65]);
  } catch {}
}

export function playClick() {
  if (loadSoundPreferences().muted) return;
  playNotes([{ freq: 740, start: 0.0, dur: 0.045, gain: 0.06, type: "sine" }]);
}

export function playSendMessage() {
  if (loadSoundPreferences().muted) return;
  playNotes([
    { freq: 520, start: 0.0, dur: 0.08, gain: 0.09 },
    { freq: 840, start: 0.055, dur: 0.12, gain: 0.08, harmonic: 2 },
  ]);
}

export function playReceiveMessage() {
  const prefs = loadSoundPreferences();
  vibrateShort();
  if (prefs.muted) return;
  playTonePattern(prefs.notificationTone);
}

export function playOpenChat() {
  if (loadSoundPreferences().muted) return;
  playNotes([
    { freq: 440, start: 0.0, dur: 0.07, gain: 0.06 },
    { freq: 620, start: 0.05, dur: 0.09, gain: 0.055 },
  ]);
}

export function playAcceptFriend() {
  const prefs = loadSoundPreferences();
  vibrateShort();
  if (prefs.muted) return;
  playNotes([
    { freq: 523.25, start: 0.0, dur: 0.14, gain: 0.1 },
    { freq: 659.25, start: 0.08, dur: 0.16, gain: 0.1 },
    { freq: 783.99, start: 0.16, dur: 0.28, gain: 0.11, harmonic: 2 },
  ]);
}

export function playDeclineFriend() {
  if (loadSoundPreferences().muted) return;
  playNotes([
    { freq: 392.0, start: 0.0, dur: 0.13, gain: 0.09 },
    { freq: 311.13, start: 0.1, dur: 0.2, gain: 0.08 },
  ]);
}

export function stopPreview() {
  if (previewTimeoutId !== null) {
    window.clearTimeout(previewTimeoutId);
    previewTimeoutId = null;
  }
  stopIncomingRingtone();
}

export function previewNotificationTone(tone: NotificationTone) {
  stopPreview();
  playTonePattern(tone);
}

export function previewRingtone(ringtone: RingtoneOption) {
  stopPreview();
  playRingtoneCycle(ringtone);
  previewTimeoutId = window.setTimeout(() => {
    previewTimeoutId = null;
  }, 2400);
}

export function startIncomingRingtone() {
  stopIncomingRingtone();
  const prefs = loadSoundPreferences();
  if (!prefs.muted) {
    playRingtoneCycle(prefs.ringtone);
    ringIntervalId = window.setInterval(() => {
      playRingtoneCycle(loadSoundPreferences().ringtone);
    }, 2400);
  }
  if (
    prefs.vibrationEnabled &&
    typeof navigator !== "undefined" &&
    typeof navigator.vibrate === "function"
  ) {
    const pulse = () => {
      try {
        navigator.vibrate([400, 250, 400]);
      } catch {}
    };
    pulse();
    vibIntervalId = window.setInterval(pulse, 1800);
  }
}

export function stopIncomingRingtone() {
  if (ringIntervalId !== null) {
    window.clearInterval(ringIntervalId);
    ringIntervalId = null;
  }
  if (vibIntervalId !== null) {
    window.clearInterval(vibIntervalId);
    vibIntervalId = null;
  }
  if (typeof navigator !== "undefined" && typeof navigator.vibrate === "function") {
    try {
      navigator.vibrate(0);
    } catch {}
  }
}
