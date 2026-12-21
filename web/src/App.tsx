import React, { useEffect, useMemo, useRef, useState, useSyncExternalStore } from "react";
import { onAuthStateChanged, signOut, type User as FirebaseUser } from "firebase/auth";
import {
  Globe,
  Info,
  MessageCircle,
  Moon,
  Plus,
  QrCode,
  Search,
  Sparkles,
  Sun,
  User as UserIcon,
  UserPlus,
  Users,
  X,
} from "lucide-react";
import { auth, isFirebaseConfigured } from "./firebase";
import { LANGUAGES, TRANSLATIONS } from "./i18n/translations";
import type {
  AppLanguageCode,
  CallSession,
  ChatMessage,
  Conversation,
  FriendRequest,
  PublicProfile,
  ThemeMode,
  UserPrivate,
} from "./types";
import {
  createCallSession,
  createGroupConversation,
  ensureUserProfile,
  openOrCreateDirectConversation,
  parseAccountId,
  respondToFriendRequest,
  searchUsers,
  sendFriendRequest,
  setPresence,
  subscribeCalls,
  subscribeConversations,
  subscribeFriendRequests,
  subscribeMessages,
  subscribePublicProfile,
  subscribeUserPrivate,
  updateCallStatus,
  updateDisplayName,
  updateUserPreferences,
} from "./services/chatService";
import { AuthView } from "./components/AuthView";
import { Avatar } from "./components/Avatar";
import { ActiveCallModal, IncomingCallBanner } from "./components/CallModal";
import {
  ChatPane,
  getConversationPeerUid,
  getConversationPhoto,
  getConversationTitle,
} from "./components/ChatPane";
import { FriendRequestsQueueCard, FriendsPanel } from "./components/FriendsPanel";
import { GroupsPanel } from "./components/GroupsPanel";
import { ProfileView } from "./components/ProfileView";
import { QrScannerModal } from "./components/QrScannerModal";
import { AboutModal, SplashScreen, YouTubeIcon } from "./components/Branding";
import { WallpaperPickerModal } from "./components/WallpaperPicker";
import { AiChatView } from "./components/AiChatView";
import { aiChatStore } from "./services/aiChatStore";
import { useVisualViewport } from "./hooks/useVisualViewport";
import { YOUTUBE_CHANNEL_URL } from "./i18n/translations";
import {
  loadSoundPreferences,
  playAcceptFriend,
  playClick,
  playDeclineFriend,
  playOpenChat,
  playReceiveMessage,
  playSendMessage,
  saveNotificationTone,
  saveRingtone,
  saveSoundMuted,
  saveVibrationEnabled,
  type NotificationTone,
  type RingtoneOption,
  type SoundPreferences,
} from "./services/soundEffects";

type ActiveTab = "chats" | "friends" | "ai" | "groups" | "profile";

const LANG_KEY = "pulsechat_lang";
const THEME_KEY = "pulsechat_theme";
const WALLPAPER_KEY = "pulsechat_wallpaper";

function loadStoredWallpaper(): string {
  try {
    return localStorage.getItem(WALLPAPER_KEY) || "preset:emerald_mist";
  } catch {
    return "preset:emerald_mist";
  }
}

function loadStoredLang(): AppLanguageCode {
  const saved = localStorage.getItem(LANG_KEY) as AppLanguageCode | null;
  return saved && TRANSLATIONS[saved] ? saved : "ar";
}

function loadStoredTheme(): ThemeMode {
  const saved = localStorage.getItem(THEME_KEY) as ThemeMode | null;
  return saved === "light" || saved === "dark" || saved === "system" ? saved : "system";
}

export default function App() {
  useVisualViewport();
  const [lang, setLang] = useState<AppLanguageCode>(loadStoredLang);
  const [themeMode, setThemeMode] = useState<ThemeMode>(loadStoredTheme);
  const [systemDark, setSystemDark] = useState(() =>
    typeof window !== "undefined" ? window.matchMedia("(prefers-color-scheme: dark)").matches : false
  );
  const [langMenuOpen, setLangMenuOpen] = useState(false);

  const [authReady, setAuthReady] = useState(!isFirebaseConfigured);
  const [fbUser, setFbUser] = useState<FirebaseUser | null>(null);
  const [me, setMe] = useState<UserPrivate | null>(null);

  const [tab, setTab] = useState<ActiveTab>("chats");
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [friendRequests, setFriendRequests] = useState<FriendRequest[]>([]);
  const [peerProfiles, setPeerProfiles] = useState<Record<string, PublicProfile>>({});
  const [calls, setCalls] = useState<CallSession[]>([]);

  const [selectedConvId, setSelectedConvId] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [chatSearch, setChatSearch] = useState("");
  const [showNewChatModal, setShowNewChatModal] = useState(false);

  const [friendQuery, setFriendQuery] = useState("");
  const [friendSearching, setFriendSearching] = useState(false);
  const [friendResults, setFriendResults] = useState<PublicProfile[] | null>(null);
  const [showScanner, setShowScanner] = useState(false);
  const [showRequestsModal, setShowRequestsModal] = useState(false);
  const [showAbout, setShowAbout] = useState(false);
  const [showWallpaper, setShowWallpaper] = useState(false);
  const [wallpaper, setWallpaper] = useState<string>(loadStoredWallpaper);
  const [showSplash, setShowSplash] = useState(true);
  const [soundPrefs, setSoundPrefs] = useState<SoundPreferences>(loadSoundPreferences);

  const [activeCallId, setActiveCallId] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const handledInviteRef = useRef(false);
  const prevUnreadTotalRef = useRef<number | null>(null);
  const prevIncomingReqCountRef = useRef<number | null>(null);

  const aiState = useSyncExternalStore(
    aiChatStore.subscribe,
    aiChatStore.getState,
    aiChatStore.getState,
  );
  const prevAiCompletedRef = useRef<number>(aiState.completedCounter);
  const currentTabRef = useRef<ActiveTab>(tab);
  currentTabRef.current = tab;

  const t = TRANSLATIONS[lang];
  const isDark = themeMode === "dark" || (themeMode === "system" && systemDark);
  const aiReplyReadyTextRef = useRef<string>(t.aiReplyReady);
  aiReplyReadyTextRef.current = t.aiReplyReady;

  function notify(msg: string) {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 3200);
  }

  useEffect(() => {
    if (aiState.completedCounter > prevAiCompletedRef.current) {
      prevAiCompletedRef.current = aiState.completedCounter;
      if (currentTabRef.current !== "ai") {
        notify(aiReplyReadyTextRef.current);
      }
    }
  }, [aiState.completedCounter]);

  // Sync language & RTL/LTR direction
  useEffect(() => {
    const meta = LANGUAGES.find((l) => l.code === lang) || LANGUAGES[0];
    document.documentElement.lang = meta.code;
    document.documentElement.dir = meta.dir;
    localStorage.setItem(LANG_KEY, lang);
  }, [lang]);

  // Listen to OS dark mode changes
  useEffect(() => {
    const mq = window.matchMedia("(prefers-color-scheme: dark)");
    const listener = (e: MediaQueryListEvent) => setSystemDark(e.matches);
    mq.addEventListener("change", listener);
    return () => mq.removeEventListener("change", listener);
  }, []);

  // Sync theme class on <html>
  useEffect(() => {
    document.documentElement.classList.toggle("dark", isDark);
    localStorage.setItem(THEME_KEY, themeMode);
  }, [isDark, themeMode]);

  // Auth listener (mandatory real account, zero guest mode)
  useEffect(() => {
    if (!auth) return;
    return onAuthStateChanged(auth, (user) => {
      setFbUser(user);
      setAuthReady(true);
      if (!user) {
        setMe(null);
        setConversations([]);
        setFriendRequests([]);
        setPeerProfiles({});
        setCalls([]);
        setSelectedConvId(null);
        setMessages([]);
        setActiveCallId(null);
        handledInviteRef.current = false;
        prevUnreadTotalRef.current = null;
        prevIncomingReqCountRef.current = null;
      }
    });
  }, []);

  // Bootstrap profile + real-time Firestore subscriptions upon sign-in
  useEffect(() => {
    if (!fbUser) return;
    let active = true;
    const unsubs: Array<() => void> = [];

    ensureUserProfile({
      uid: fbUser.uid,
      displayName: fbUser.displayName || fbUser.email?.split("@")[0] || "PulseChat User",
      email: fbUser.email || "",
      photoUrl: fbUser.photoURL || undefined,
      language: lang,
      themeMode,
    })
      .then((profile) => {
        if (!active) return;
        setMe(profile);
        if (profile.language && TRANSLATIONS[profile.language]) setLang(profile.language);
        if (profile.themeMode) setThemeMode(profile.themeMode);
      })
      .catch(() => {
        if (active) notify(t.signInFailed);
      });

    unsubs.push(
      subscribeUserPrivate(fbUser.uid, (u) => {
        if (u) setMe(u);
      })
    );
    unsubs.push(subscribeFriendRequests(fbUser.uid, setFriendRequests));
    unsubs.push(subscribeConversations(fbUser.uid, setConversations));
    unsubs.push(subscribeCalls(fbUser.uid, setCalls));

    const handleVis = () => {
      setPresence(fbUser.uid, document.visibilityState === "visible").catch(() => {});
    };
    const handleUnload = () => {
      setPresence(fbUser.uid, false).catch(() => {});
    };
    document.addEventListener("visibilitychange", handleVis);
    window.addEventListener("beforeunload", handleUnload);

    return () => {
      active = false;
      unsubs.forEach((fn) => fn());
      document.removeEventListener("visibilitychange", handleVis);
      window.removeEventListener("beforeunload", handleUnload);
    };
  }, [fbUser?.uid]);

  // Subscribe to messages for the open conversation
  useEffect(() => {
    if (!fbUser || !selectedConvId) {
      setMessages([]);
      return;
    }
    return subscribeMessages(selectedConvId, fbUser.uid, setMessages);
  }, [fbUser?.uid, selectedConvId]);

  // Derived friend requests & accepted friends list
  const incomingRequests = useMemo(
    () => friendRequests.filter((r) => me && r.toUid === me.userId && r.status === "pending"),
    [friendRequests, me]
  );
  const outgoingRequests = useMemo(
    () => friendRequests.filter((r) => me && r.fromUid === me.userId && r.status === "pending"),
    [friendRequests, me]
  );
  const acceptedFriendUids = useMemo(() => {
    if (!me) return [];
    const uids = new Set<string>();
    for (const r of friendRequests) {
      if (r.status === "accepted") {
        const other = r.fromUid === me.userId ? r.toUid : r.fromUid;
        if (other !== me.userId) uids.add(other);
      }
    }
    for (const c of conversations) {
      if (c.type === "direct") {
        const other = getConversationPeerUid(c, me.userId);
        if (other) uids.add(other);
      }
    }
    return Array.from(uids);
  }, [friendRequests, conversations, me]);

  // Keep peer profiles (online dot, live displayName, avatar) synced
  useEffect(() => {
    if (!fbUser || acceptedFriendUids.length === 0) return;
    const validUids = acceptedFriendUids.filter(Boolean);
    const unsubs = validUids.map((uid) =>
      subscribePublicProfile(uid, (prof) => {
        if (prof) {
          setPeerProfiles((prev) => ({ ...prev, [uid]: prof }));
        }
      })
    );
    return () => unsubs.forEach((fn) => fn());
  }, [fbUser?.uid, acceptedFriendUids.join(",")]);

  const friends: PublicProfile[] = useMemo(() => {
    if (!me) return [];
    return friendRequests
      .filter((r) => r.status === "accepted")
      .map((r) => {
        const isFromMe = r.fromUid === me.userId;
        const otherUid = isFromMe ? r.toUid : r.fromUid;
        const live = peerProfiles[otherUid];
        if (live) return live;
        const fallbackName = isFromMe ? r.toName : r.fromName;
        return {
          id: otherUid,
          userId: otherUid,
          accountId: isFromMe ? r.toAccountId : r.fromAccountId,
          displayName: fallbackName,
          displayNameLower: fallbackName.toLowerCase(),
          photoUrl: isFromMe ? r.toPhotoUrl : r.fromPhotoUrl,
          online: false,
        };
      });
  }, [friendRequests, peerProfiles, me]);

  // Handle ?add=PX-XXXXXX deep invite link after login
  useEffect(() => {
    if (!me || handledInviteRef.current) return;
    const raw = new URLSearchParams(window.location.search).get("add");
    const inviteId = raw ? parseAccountId(raw) : null;
    if (inviteId) {
      handledInviteRef.current = true;
      setTab("friends");
      setFriendQuery(inviteId);
      runFriendSearch(inviteId);
      window.history.replaceState({}, "", window.location.pathname);
    }
  }, [me]);

  // Automatically close ActiveCallModal if remote peer ends/declines the call
  const activeCall = useMemo(
    () => (activeCallId ? calls.find((c) => c.id === activeCallId) || null : null),
    [calls, activeCallId]
  );
  useEffect(() => {
    if (activeCall && (activeCall.status === "ended" || activeCall.status === "declined" || activeCall.status === "missed")) {
      notify(activeCall.status === "declined" ? t.callDeclined : t.callEnded);
      setActiveCallId(null);
    }
  }, [activeCall?.status]);

  const incomingCall = useMemo(() => {
    if (!me) return null;
    return (
      calls.find((c) => c.calleeId === me.userId && c.status === "ringing" && c.id !== activeCallId) ||
      null
    );
  }, [calls, me, activeCallId]);

  const selectedConversation = useMemo(
    () => conversations.find((c) => c.id === selectedConvId) || null,
    [conversations, selectedConvId]
  );

  const filteredConversations = useMemo(() => {
    const q = chatSearch.trim().toLowerCase();
    if (!q || !me) return conversations;
    return conversations.filter((c) =>
      getConversationTitle(c, me.userId).toLowerCase().includes(q)
    );
  }, [conversations, chatSearch, me]);

  const groups = useMemo(() => conversations.filter((c) => c.type === "group"), [conversations]);
  const totalUnread = useMemo(
    () => (me ? conversations.reduce((acc, c) => acc + (c.unreadCounts[me.userId] || 0), 0) : 0),
    [conversations, me]
  );

  // Play notification chime + short vibration when new unread messages arrive after initial load
  useEffect(() => {
    if (!me) return;
    if (prevUnreadTotalRef.current === null) {
      prevUnreadTotalRef.current = totalUnread;
      return;
    }
    if (totalUnread > prevUnreadTotalRef.current) {
      playReceiveMessage();
    }
    prevUnreadTotalRef.current = totalUnread;
  }, [totalUnread, me]);

  // Play notification chime + short vibration when new incoming friend requests arrive
  useEffect(() => {
    if (!me) return;
    const count = incomingRequests.length;
    if (prevIncomingReqCountRef.current === null) {
      prevIncomingReqCountRef.current = count;
      return;
    }
    if (count > prevIncomingReqCountRef.current) {
      playReceiveMessage();
    }
    prevIncomingReqCountRef.current = count;
  }, [incomingRequests.length, me]);

  async function runFriendSearch(override?: string) {
    const q = (override ?? friendQuery).trim();
    if (!q) return;
    setFriendSearching(true);
    try {
      const results = await searchUsers(q);
      setFriendResults(results);
    } catch (err) {
      setFriendResults([]);
      const msg = err instanceof Error ? err.message : String(err);
      notify(msg);
    } finally {
      setFriendSearching(false);
    }
  }

  function handleSelectLanguage(code: AppLanguageCode) {
    setLang(code);
    if (me) updateUserPreferences(me.userId, { language: code }).catch(() => {});
  }

  function handleSelectTheme(mode: ThemeMode) {
    setThemeMode(mode);
    if (me) updateUserPreferences(me.userId, { themeMode: mode }).catch(() => {});
  }

  function handleToggleTheme() {
    handleSelectTheme(isDark ? "light" : "dark");
  }

  function handleSelectWallpaper(value: string) {
    setWallpaper(value);
    try {
      localStorage.setItem(WALLPAPER_KEY, value);
    } catch {
      notify(t.fileTooLargeNotice);
    }
  }

  function handleToggleSoundMuted() {
    setSoundPrefs((prev) => {
      const next = { ...prev, muted: !prev.muted };
      saveSoundMuted(next.muted);
      if (!next.muted) playClick();
      return next;
    });
  }

  function handleToggleVibration() {
    setSoundPrefs((prev) => {
      const next = { ...prev, vibrationEnabled: !prev.vibrationEnabled };
      saveVibrationEnabled(next.vibrationEnabled);
      playClick();
      return next;
    });
  }

  function handleSelectNotificationTone(tone: NotificationTone) {
    setSoundPrefs((prev) => ({ ...prev, notificationTone: tone }));
    saveNotificationTone(tone);
  }

  function handleSelectRingtone(ringtone: RingtoneOption) {
    setSoundPrefs((prev) => ({ ...prev, ringtone }));
    saveRingtone(ringtone);
  }

  async function handleStartChatWithFriend(friend: PublicProfile) {
    if (!me) return;
    playOpenChat();
    const convId = await openOrCreateDirectConversation(me, friend);
    setSelectedConvId(convId);
    setTab("chats");
    setShowNewChatModal(false);
  }

  async function handleStartCall(type: "voice" | "video", peer: PublicProfile) {
    if (!me || !selectedConversation) return;
    const callId = await createCallSession({
      conversationId: selectedConversation.id,
      me,
      callee: peer,
      type,
    });
    setActiveCallId(callId);
  }

  async function handleSignOut() {
    if (fbUser) await setPresence(fbUser.uid, false).catch(() => {});
    if (auth) await signOut(auth);
  }

  // Optional launch Splash screen with PulseChat logo, developer credit, and YouTube link
  if (showSplash) {
    return <SplashScreen t={t} onFinish={() => setShowSplash(false)} />;
  }

  // Splash while checking auth session
  if (!authReady) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#F5F8F7] dark:bg-[#0B1412]">
        <div className="h-10 w-10 animate-spin rounded-full border-4 border-[#096E5E] border-t-transparent" />
      </div>
    );
  }

  // Mandatory authentication wall (no guest mode, no demo data)
  if (!isFirebaseConfigured || !fbUser) {
    return (
      <AuthView
        t={t}
        lang={lang}
        isDark={isDark}
        onSelectLang={handleSelectLanguage}
        onToggleTheme={handleToggleTheme}
      />
    );
  }

  const showSidebarOnMobile = !selectedConversation || tab === "ai";

  return (
    <div className="aurora-bg app-viewport flex w-full overflow-hidden text-[#082022] dark:text-[#E6F7F4]">
      {/* Sidebar */}
      <aside
        className={`${
          showSidebarOnMobile ? "flex" : "hidden"
        } glass-panel md:flex h-full min-h-0 w-full md:w-[340px] lg:w-[390px] shrink-0 flex-col border-e`}
      >
        {/* Top Bar */}
        <header
          className={`${
            tab === "ai" ? "ai-hide-on-kbd " : ""
          }flex shrink-0 items-center justify-between gap-2 border-b border-[#007B68]/10 dark:border-[#00E5B4]/15 px-4 py-3`}
        >
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="aurora-gradient-btn flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white">
              <MessageCircle className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              <div className="truncate font-bold leading-tight">{t.appName}</div>
              {me?.accountId && (
                <div className="text-[11px] font-semibold text-[#007B68] dark:text-[#00E5B4]">
                  {me.accountId}
                </div>
              )}
            </div>
          </div>

          <div className="flex flex-nowrap items-center gap-2 shrink-0">
            {tab !== "ai" && (
              <button
                onClick={() => {
                  playClick();
                  setShowRequestsModal(true);
                }}
                className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full hover:bg-[#D0F7EE]/70 dark:hover:bg-[#10242A] transition"
                aria-label={t.friendRequestsQueueTitle}
                title={t.friendRequestsQueueTitle}
              >
                <UserPlus className="h-4 w-4 text-[#007B68] dark:text-[#00E5B4]" />
                {incomingRequests.length > 0 && (
                  <span className="absolute -top-0.5 -end-0.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-red-600 px-1 text-[9px] font-bold text-white shadow">
                    {incomingRequests.length > 99 ? "99+" : incomingRequests.length}
                  </span>
                )}
              </button>
            )}
            <button
              onClick={handleToggleTheme}
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition ${
                tab === "ai"
                  ? "glass-card text-[#007B68] dark:text-[#00E5B4] hover:scale-105"
                  : "hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
              }`}
              aria-label={t.themeLabel}
              title={t.themeLabel}
            >
              {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
            <div className="relative shrink-0">
              <button
                onClick={() => setLangMenuOpen((o) => !o)}
                className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition ${
                  tab === "ai"
                    ? "glass-card text-[#007B68] dark:text-[#00E5B4] hover:scale-105"
                    : "hover:bg-[#D0F7EE]/70 dark:hover:bg-[#10242A]"
                }`}
                aria-label={t.languageLabel}
                title={t.languageLabel}
              >
                <Globe className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
              </button>
              {langMenuOpen && (
                <div className="absolute end-0 mt-1 w-44 rounded-2xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] shadow-xl py-1 z-40">
                  {LANGUAGES.map((l) => (
                    <button
                      key={l.code}
                      onClick={() => {
                        handleSelectLanguage(l.code);
                        setLangMenuOpen(false);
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
            {tab !== "ai" && (
              <>
                <a
                  href={YOUTUBE_CHANNEL_URL}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-[#FF0000] hover:bg-red-50 dark:hover:bg-red-950/30 transition"
                  aria-label={t.myYouTubeButton}
                  title={t.myYouTubeButton}
                >
                  <YouTubeIcon className="h-5 w-5" />
                </a>
                <button
                  onClick={() => setShowAbout(true)}
                  className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full hover:bg-slate-100 dark:hover:bg-[#1B2E29] transition"
                  aria-label={t.aboutTitle}
                  title={t.aboutTitle}
                >
                  <Info className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
                </button>
              </>
            )}
          </div>
        </header>

        {/* Scrollable Tab Body */}
        <div className={`flex-1 min-h-0 ${tab === "ai" ? "overflow-hidden flex flex-col" : "messages-scroll"}`}>
          {tab === "chats" && (
            <div className="space-y-3 p-3">
              <div className="flex items-center gap-2">
                <div className="relative flex-1">
                  <Search className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    value={chatSearch}
                    onChange={(e) => setChatSearch(e.target.value)}
                    placeholder={t.searchChatsHint}
                    className="w-full rounded-full border border-slate-200 dark:border-slate-700 bg-[#F5F8F7] dark:bg-[#0B1412] ps-9 pe-4 py-2 text-sm outline-none focus:border-[#096E5E]"
                  />
                </div>
                <button
                  onClick={() => setShowNewChatModal(true)}
                  className="aurora-gradient-btn flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white transition hover:scale-105 active:scale-95"
                  aria-label={t.newChat}
                  title={t.newChat}
                >
                  <Plus className="h-5 w-5" />
                </button>
              </div>

              {incomingRequests.length > 0 && (
                <button
                  onClick={() => {
                    playClick();
                    setShowRequestsModal(true);
                  }}
                  className="glass-card flex w-full items-center gap-2.5 rounded-full px-3.5 py-2.5 text-start ring-1 ring-[#00997E]/40 dark:ring-[#00E5B4]/45 transition hover:scale-[1.01]"
                >
                  <span className="aurora-gradient-btn flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-white">
                    <UserPlus className="h-4 w-4" />
                  </span>
                  <span className="min-w-0 flex-1 truncate text-xs font-bold">
                    {t.friendRequestsQueueTitle}
                  </span>
                  <span className="flex h-5 min-w-[20px] items-center justify-center rounded-full bg-red-600 px-1.5 text-[10px] font-bold text-white">
                    {incomingRequests.length}
                  </span>
                </button>
              )}

              {filteredConversations.length === 0 ? (
                <div className="flex flex-col items-center justify-center py-14 px-5 text-center space-y-3">
                  <div className="flex h-16 w-16 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
                    <MessageCircle className="h-8 w-8" />
                  </div>
                  <h2 className="font-bold text-base">
                    {chatSearch ? t.emptySearchResults : t.noChatsTitle}
                  </h2>
                  {!chatSearch && (
                    <>
                      <p className="text-xs text-slate-500 leading-relaxed max-w-xs">
                        {t.noChatsSubtitle}
                      </p>
                      <div className="flex items-center gap-2 pt-1">
                        <button
                          onClick={() => setTab("friends")}
                          className="rounded-full bg-[#096E5E] text-white px-5 py-2 text-xs font-semibold hover:bg-[#075347] shadow-sm transition"
                        >
                          {t.addFriendCta}
                        </button>
                        <button
                          onClick={() => setShowScanner(true)}
                          className="flex items-center gap-1.5 rounded-full border border-[#096E5E] text-[#096E5E] dark:border-[#43CFAF] dark:text-[#43CFAF] px-4 py-2 text-xs font-semibold transition"
                        >
                          <QrCode className="h-4 w-4" />
                          <span>{t.scanQrCta}</span>
                        </button>
                      </div>
                    </>
                  )}
                </div>
              ) : (
                <div className="space-y-1">
                  {filteredConversations.map((conv) => {
                    if (!me) return null;
                    const title = getConversationTitle(conv, me.userId);
                    const photo = getConversationPhoto(conv, me.userId);
                    const peerUid = getConversationPeerUid(conv, me.userId);
                    const peerOnline = peerUid ? peerProfiles[peerUid]?.online || false : undefined;
                    const unread = conv.unreadCounts[me.userId] || 0;
                    const isTyping = conv.typingUids.some((u) => u !== me.userId);
                    const isSelected = conv.id === selectedConvId;
                    const timeStr = conv.lastMessageAt
                      ? conv.lastMessageAt
                          .toDate()
                          .toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })
                      : "";

                    return (
                      <button
                        key={conv.id}
                        onClick={() => {
                          playOpenChat();
                          setSelectedConvId(conv.id);
                        }}
                        className={`flex w-full items-center gap-3 rounded-2xl p-2.5 text-start transition ${
                          isSelected
                            ? "bg-[#D4F2EA] dark:bg-[#144239]"
                            : "hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
                        }`}
                      >
                        <Avatar
                          name={title}
                          photoUrl={photo}
                          size={46}
                          online={peerOnline}
                          isGroup={conv.type === "group"}
                        />
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center justify-between gap-2">
                            <span className="truncate font-semibold text-sm">{title}</span>
                            {timeStr && (
                              <span className="shrink-0 text-[10px] text-slate-400">{timeStr}</span>
                            )}
                          </div>
                          <div className="flex items-center justify-between gap-2 mt-0.5">
                            <span
                              className={`truncate text-xs ${
                                isTyping
                                  ? "font-medium text-[#096E5E] dark:text-[#43CFAF]"
                                  : "text-slate-500"
                              }`}
                            >
                              {isTyping
                                ? t.typingNow
                                : conv.lastMessageText || t.noMessagesYet}
                            </span>
                            {unread > 0 && (
                              <span className="flex h-5 min-w-[20px] items-center justify-center rounded-full bg-[#096E5E] px-1.5 text-[10px] font-bold text-white">
                                {unread}
                              </span>
                            )}
                          </div>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          )}

          {tab === "friends" && me && (
            <FriendsPanel
              t={t}
              me={me}
              searchQuery={friendQuery}
              onSearchQueryChange={setFriendQuery}
              searching={friendSearching}
              searchResults={friendResults}
              onSearch={() => runFriendSearch()}
              onOpenScanner={() => setShowScanner(true)}
              incomingRequests={incomingRequests}
              outgoingRequests={outgoingRequests}
              friends={friends}
              allRequests={friendRequests}
              onSendRequest={async (target) => {
                try {
                  await sendFriendRequest(me, target);
                  playSendMessage();
                  notify(t.requestSent);
                } catch (err) {
                  notify(err instanceof Error ? err.message : String(err));
                }
              }}
              onRespondRequest={async (reqId, accept) => {
                try {
                  await respondToFriendRequest(reqId, accept);
                  if (accept) playAcceptFriend();
                  else playDeclineFriend();
                } catch (err) {
                  notify(err instanceof Error ? err.message : String(err));
                }
              }}
              onAcceptAllRequests={async () => {
                try {
                  await Promise.all(
                    incomingRequests.map((req) => respondToFriendRequest(req.id, true))
                  );
                  playAcceptFriend();
                } catch (err) {
                  notify(err instanceof Error ? err.message : String(err));
                }
              }}
              onStartChat={handleStartChatWithFriend}
            />
          )}

          {tab === "ai" && (
            <div className="h-full md:hidden flex-1 min-h-0">
              <AiChatView t={t} lang={lang} onNotify={notify} />
            </div>
          )}

          {tab === "ai" && (
            <div className="hidden md:flex h-full flex-col items-center justify-center p-6 text-center space-y-3">
              <div className="flex h-16 w-16 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
                <Sparkles className="h-8 w-8" />
              </div>
              <h2 className="text-base font-bold">{t.aiWelcomeTitle}</h2>
              <p className="text-xs text-slate-500 leading-relaxed max-w-xs">
                {t.aiWelcomeSubtitle}
              </p>
            </div>
          )}

          {tab === "groups" && (
            <GroupsPanel
              t={t}
              groups={groups}
              friends={friends}
              selectedConvId={selectedConvId}
              onSelectGroup={(id) => {
                playOpenChat();
                setSelectedConvId(id);
              }}
              onCreateGroup={async (title, members) => {
                if (!me) return;
                playSendMessage();
                const convId = await createGroupConversation(me, title, members);
                setSelectedConvId(convId);
                setTab("chats");
              }}
            />
          )}

          {tab === "profile" && (
            <ProfileView
              t={t}
              user={me}
              lang={lang}
              themeMode={themeMode}
              soundPrefs={soundPrefs}
              onToggleSoundMuted={handleToggleSoundMuted}
              onToggleVibration={handleToggleVibration}
              onSelectNotificationTone={handleSelectNotificationTone}
              onSelectRingtone={handleSelectRingtone}
              onSelectLang={handleSelectLanguage}
              onSelectTheme={handleSelectTheme}
              onUpdateName={(name) => {
                if (me) updateDisplayName(me.userId, me.accountId, name).catch(() => {});
              }}
              onOpenWallpaper={() => setShowWallpaper(true)}
              onOpenAbout={() => setShowAbout(true)}
              onNotify={notify}
              onSignOut={handleSignOut}
            />
          )}
        </div>

        {/* Bottom Navigation Bar — Futuristic Floating Circular Pill Dock */}
        <nav
          className={`${
            tab === "ai" ? "ai-hide-on-kbd " : ""
          }glass-card dock-safe-bottom mx-2.5 mt-1 shrink-0 grid grid-cols-5 gap-1 rounded-full p-1.5`}
        >
          {[
            { id: "chats" as ActiveTab, label: t.tabChats, icon: MessageCircle, badge: totalUnread },
            { id: "friends" as ActiveTab, label: t.tabFriends, icon: UserIcon, badge: incomingRequests.length },
            {
              id: "ai" as ActiveTab,
              label: t.tabAi,
              icon: Sparkles,
              badge: aiState.thinking && tab !== "ai" ? 1 : 0,
            },
            { id: "groups" as ActiveTab, label: t.tabGroups, icon: Users, badge: 0 },
            { id: "profile" as ActiveTab, label: t.tabProfile, icon: QrCode, badge: 0 },
          ].map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                onClick={() => {
                  playClick();
                  setTab(item.id);
                }}
                className={`relative flex flex-col items-center gap-0.5 rounded-full py-2 px-1 text-[10px] font-medium transition ${
                  active
                    ? "aurora-pill-active text-[#007B68] dark:text-[#00E5B4] font-bold"
                    : "text-slate-600 dark:text-[#8FB8B5] hover:bg-[#D0F7EE]/40 dark:hover:bg-[#10242A]/70"
                }`}
              >
                <Icon className="h-5 w-5" />
                <span className="truncate max-w-full">{item.label}</span>
                {item.badge > 0 && (
                  <span className="absolute top-0.5 end-1.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-red-600 px-1 text-[9px] font-bold text-white shadow">
                    {item.badge}
                  </span>
                )}
              </button>
            );
          })}
        </nav>
      </aside>

      {/* Main Conversation / AI Assistant Pane */}
      <main
        className={`${
          selectedConversation && tab !== "ai" ? "flex" : "hidden md:flex"
        } h-full min-h-0 flex-1 flex-col min-w-0 overflow-hidden bg-transparent`}
      >
        {tab === "ai" ? (
          <AiChatView t={t} lang={lang} onNotify={notify} />
        ) : selectedConversation && me ? (
          <ChatPane
            t={t}
            me={me}
            conversation={selectedConversation}
            messages={messages}
            peerProfile={
              getConversationPeerUid(selectedConversation, me.userId)
                ? peerProfiles[getConversationPeerUid(selectedConversation, me.userId)!] || null
                : null
            }
            friends={friends}
            wallpaper={wallpaper}
            isDark={isDark}
            onOpenWallpaper={() => setShowWallpaper(true)}
            onBack={() => setSelectedConvId(null)}
            onStartCall={handleStartCall}
            onNotify={notify}
          />
        ) : (
          <div className="flex flex-1 flex-col items-center justify-center p-8 text-center space-y-4">
            <div className="flex h-20 w-20 items-center justify-center rounded-3xl bg-gradient-to-br from-[#096E5E] to-[#05352C] text-white shadow-lg">
              <MessageCircle className="h-10 w-10" />
            </div>
            <h1 className="text-2xl font-bold">{t.appName}</h1>
            <p className="max-w-sm text-sm text-slate-500 leading-relaxed">{t.selectChatPrompt}</p>
            <div className="flex items-center gap-2">
              <button
                onClick={() => setTab("friends")}
                className="rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-6 py-2.5 text-sm font-semibold shadow-sm transition"
              >
                {t.addFriendCta}
              </button>
              <button
                onClick={() => setShowScanner(true)}
                className="flex items-center gap-1.5 rounded-full border border-[#096E5E] text-[#096E5E] dark:border-[#43CFAF] dark:text-[#43CFAF] px-5 py-2.5 text-sm font-semibold transition"
              >
                <QrCode className="h-4 w-4" />
                <span>{t.scanQrCta}</span>
              </button>
            </div>
          </div>
        )}
      </main>

      {/* New Chat Modal */}
      {showNewChatModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm rounded-3xl bg-white dark:bg-[#12201C] p-6 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold">{t.newChat}</h3>
              <button onClick={() => setShowNewChatModal(false)} className="rounded-full p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label={t.close}>
                <X className="h-5 w-5" />
              </button>
            </div>
            {friends.length === 0 ? (
              <div className="space-y-3 text-center py-4">
                <p className="text-sm text-slate-500">{t.friendsEmptyTitle}</p>
                <button
                  onClick={() => {
                    setShowNewChatModal(false);
                    setTab("friends");
                  }}
                  className="rounded-full bg-[#096E5E] text-white px-5 py-2 text-sm font-semibold"
                >
                  {t.addFriendCta}
                </button>
              </div>
            ) : (
              <div className="max-h-72 space-y-2 overflow-y-auto">
                {friends.map((f) => (
                  <button
                    key={f.userId}
                    onClick={() => handleStartChatWithFriend(f)}
                    className="flex w-full items-center gap-3 rounded-2xl p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29] text-start"
                  >
                    <Avatar name={f.displayName} photoUrl={f.photoUrl} size={40} online={f.online} />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-sm font-semibold">{f.displayName}</div>
                      <div className="text-xs text-slate-500">{f.accountId}</div>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* QR Scanner Modal */}
      {showScanner && (
        <QrScannerModal
          t={t}
          onScanned={(accountId) => {
            setShowScanner(false);
            setTab("friends");
            setFriendQuery(accountId);
            runFriendSearch(accountId);
          }}
          onClose={() => setShowScanner(false)}
        />
      )}

      {/* Incoming Call Banner */}
      {incomingCall && (
        <IncomingCallBanner
          t={t}
          call={incomingCall}
          onAccept={() => setActiveCallId(incomingCall.id)}
          onDecline={() => updateCallStatus(incomingCall.id, "declined").catch(() => {})}
        />
      )}

      {/* Active WebRTC Call Modal */}
      {activeCall && me && (
        <ActiveCallModal
          t={t}
          call={activeCall}
          currentUserId={me.userId}
          currentUserName={me.displayName}
          onNotify={notify}
          onEnd={() => {
            updateCallStatus(activeCall.id, "ended").catch(() => {});
            setActiveCallId(null);
          }}
        />
      )}

      {/* Friend Requests Acceptance Modal */}
      {showRequestsModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 backdrop-blur-sm p-4"
          onClick={() => setShowRequestsModal(false)}
        >
          <div
            className="w-full max-w-md space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex justify-end">
              <button
                onClick={() => setShowRequestsModal(false)}
                className="glass-card flex h-10 w-10 items-center justify-center rounded-full text-slate-700 dark:text-slate-200 hover:scale-105 transition"
                aria-label={t.close}
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <FriendRequestsQueueCard
              t={t}
              incomingRequests={incomingRequests}
              onRespondRequest={async (reqId, accept) => {
                try {
                  await respondToFriendRequest(reqId, accept);
                  if (accept) playAcceptFriend();
                  else playDeclineFriend();
                } catch (err) {
                  notify(err instanceof Error ? err.message : String(err));
                }
              }}
              onAcceptAll={async () => {
                try {
                  await Promise.all(
                    incomingRequests.map((req) => respondToFriendRequest(req.id, true))
                  );
                  playAcceptFriend();
                } catch (err) {
                  notify(err instanceof Error ? err.message : String(err));
                }
              }}
            />
          </div>
        </div>
      )}

      {/* About & Developer Modal */}
      {showAbout && <AboutModal t={t} onClose={() => setShowAbout(false)} />}

      {/* Chat Wallpaper Picker Modal */}
      {showWallpaper && (
        <WallpaperPickerModal
          t={t}
          current={wallpaper}
          isDark={isDark}
          onSelect={handleSelectWallpaper}
          onNotify={notify}
          onClose={() => setShowWallpaper(false)}
        />
      )}

      {/* Toast Notification */}
      {toast && (
        <div className="fixed bottom-[calc(4.75rem+env(safe-area-inset-bottom))] left-1/2 z-50 -translate-x-1/2 rounded-full bg-[#0A322A] text-white px-5 py-2.5 text-sm shadow-xl">
          {toast}
        </div>
      )}
    </div>
  );
}
