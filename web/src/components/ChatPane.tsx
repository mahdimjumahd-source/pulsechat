import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  ArrowRight,
  Check,
  CheckCheck,
  ClipboardPaste,
  FileText,
  Image as ImageIcon,
  LogOut,
  Mic,
  Paperclip,
  Pencil,
  Phone,
  Reply,
  Search,
  Send,
  Smile,
  Square,
  Trash2,
  UserPlus,
  Video,
  Wallpaper,
  X,
} from "lucide-react";
import type { ChatMessage, Conversation, PublicProfile, UserPrivate } from "../types";
import type { Strings } from "../i18n/translations";
import { Avatar } from "./Avatar";
import { wallpaperStyleFor } from "./WallpaperPicker";
import {
  addGroupMembers,
  compressImageFile,
  deleteMessageForEveryone,
  deleteMessageForMe,
  editMessage,
  leaveGroup,
  markConversationRead,
  sendMessage,
  setTyping,
} from "../services/chatService";
import { playSendMessage } from "../services/soundEffects";
import { scheduleScrollToBottom } from "../hooks/useVisualViewport";

const QUICK_EMOJIS = ["😊", "❤️", "👍", "😂", "🙏", "🎉", "🔥", "👌", "😍", "🤝"];

interface ChatPaneProps {
  t: Strings;
  me: UserPrivate;
  conversation: Conversation;
  messages: ChatMessage[];
  peerProfile: PublicProfile | null;
  friends: PublicProfile[];
  wallpaper: string;
  isDark: boolean;
  onOpenWallpaper: () => void;
  onBack: () => void;
  onStartCall: (type: "voice" | "video", peer: PublicProfile) => void;
  onNotify: (msg: string) => void;
}

export function getConversationTitle(conv: Conversation, myUid: string): string {
  if (conv.type === "group") return conv.title || "Group";
  const other = conv.memberUids.find((u) => u !== myUid) || myUid;
  return conv.memberNames[other] || "User";
}

export function getConversationPhoto(conv: Conversation, myUid: string): string | undefined {
  if (conv.type === "group") return conv.photoUrl || undefined;
  const other = conv.memberUids.find((u) => u !== myUid);
  return other ? conv.memberPhotos?.[other] || undefined : undefined;
}

export function getConversationPeerUid(conv: Conversation, myUid: string): string | null {
  if (conv.type === "group") return null;
  return conv.memberUids.find((u) => u !== myUid) || null;
}

interface MessageBubbleProps {
  msg: ChatMessage;
  isGroup: boolean;
  myUid: string;
  isActive: boolean;
  t: Strings;
  onToggleActive: (id: string) => void;
  onReply: (msg: ChatMessage) => void;
  onEdit: (msg: ChatMessage) => void;
  onDeleteForMe: (msg: ChatMessage) => void;
  onDeleteForEveryone: (msg: ChatMessage) => void;
}

const MessageBubble = React.memo<MessageBubbleProps>(
  ({
    msg,
    isGroup,
    myUid,
    isActive,
    t,
    onToggleActive,
    onReply,
    onEdit,
    onDeleteForMe,
    onDeleteForEveryone,
  }) => {
    const mine = msg.senderId === myUid;
    const isRead = msg.readByUids.some((u) => u !== myUid);
    const isDelivered = msg.deliveredToUids.some((u) => u !== myUid) || isRead;
    const timeStr = msg.createdAt
      ? msg.createdAt.toDate().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })
      : "";

    return (
      <div className={`flex group ${mine ? "justify-end" : "justify-start"}`}>
        <div
          onClick={() => onToggleActive(msg.id)}
          className={`max-w-[78%] sm:max-w-[65%] rounded-2xl px-3.5 py-2 shadow-sm ${
            mine
              ? "bg-[#D9F5EC] text-[#0B2E26] dark:bg-[#14473B] dark:text-[#E5F7F1]"
              : "bg-white text-[#12211D] dark:bg-[#192B26] dark:text-[#E5F0EC]"
          }`}
        >
          {isGroup && !mine && (
            <div className="text-[11px] font-bold text-[#096E5E] dark:text-[#43CFAF] mb-0.5">
              {msg.senderName}
            </div>
          )}
          {msg.replyToMessageId && !msg.deletedForAll && (
            <div className="mb-1.5 rounded-lg bg-black/5 dark:bg-white/10 px-2.5 py-1 text-xs">
              <div className="font-bold text-[#096E5E] dark:text-[#43CFAF]">{msg.replyToSenderName}</div>
              <div className="truncate opacity-80">{msg.replyToText}</div>
            </div>
          )}
          {msg.deletedForAll ? (
            <p className="text-sm italic opacity-60">{t.messageDeletedAll}</p>
          ) : msg.type === "image" && msg.mediaDataBase64 ? (
            <div className="space-y-1.5">
              <img
                src={`data:image/jpeg;base64,${msg.mediaDataBase64}`}
                alt={msg.mediaName}
                loading="lazy"
                decoding="async"
                className="max-h-64 rounded-xl object-cover"
              />
              {msg.text && msg.text !== t.imageMessageLabel && (
                <p className="text-sm whitespace-pre-wrap break-words">{msg.text}</p>
              )}
            </div>
          ) : msg.type === "voice" && msg.mediaDataBase64 ? (
            <audio
              controls
              src={`data:${msg.mediaMimeType || "audio/webm"};base64,${msg.mediaDataBase64}`}
              className="max-w-[230px]"
            />
          ) : msg.type === "file" && msg.mediaDataBase64 ? (
            <a
              href={`data:${msg.mediaMimeType || "application/octet-stream"};base64,${msg.mediaDataBase64}`}
              download={msg.mediaName || "file"}
              className="flex items-center gap-2 underline text-sm"
            >
              <FileText className="h-4 w-4 shrink-0" />
              <span className="truncate">{msg.mediaName || msg.text}</span>
            </a>
          ) : (
            <p className="text-[15px] whitespace-pre-wrap break-words">{msg.text}</p>
          )}

          <div className="mt-1 flex items-center justify-end gap-1.5 text-[10px] opacity-65">
            <div
              className={`${
                isActive ? "flex" : "hidden group-hover:flex"
              } items-center gap-1.5 me-2`}
              onClick={(ev) => ev.stopPropagation()}
            >
              <button
                onClick={() => onReply(msg)}
                title={t.reply}
                aria-label={t.reply}
                className="rounded-full p-1 hover:bg-black/10 dark:hover:bg-white/10"
              >
                <Reply className="h-3.5 w-3.5" />
              </button>
              {mine && !msg.deletedForAll && ["text", "image", "file"].includes(msg.type) && (
                <button
                  onClick={() => onEdit(msg)}
                  title={t.editMessage}
                  aria-label={t.editMessage}
                  className="rounded-full p-1 hover:bg-black/10 dark:hover:bg-white/10 text-[#096E5E] dark:text-[#43CFAF]"
                >
                  <Pencil className="h-3.5 w-3.5" />
                </button>
              )}
              <button
                onClick={() => onDeleteForMe(msg)}
                title={t.deleteForMe}
                aria-label={t.deleteForMe}
                className="rounded-full p-1 hover:bg-black/10 dark:hover:bg-white/10"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
              {mine && !msg.deletedForAll && (
                <button
                  onClick={() => onDeleteForEveryone(msg)}
                  className="rounded-full p-1 text-red-600 hover:bg-red-500/15"
                  title={t.deleteForEveryone}
                  aria-label={t.deleteForEveryone}
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>
            {msg.edited && !msg.deletedForAll && (
              <span className="italic">{t.editedLabel} •</span>
            )}
            <span>{timeStr}</span>
            {mine && !msg.deletedForAll && (
              isDelivered ? (
                <CheckCheck className={`h-3.5 w-3.5 ${isRead ? "text-sky-500" : ""}`} />
              ) : (
                <Check className="h-3.5 w-3.5" />
              )
            )}
          </div>
        </div>
      </div>
    );
  }
);

export const ChatPane: React.FC<ChatPaneProps> = ({
  t,
  me,
  conversation,
  messages,
  peerProfile,
  friends,
  wallpaper,
  isDark,
  onOpenWallpaper,
  onBack,
  onStartCall,
  onNotify,
}) => {
  const isGroup = conversation.type === "group";
  const title = getConversationTitle(conversation, me.userId);
  const photo = getConversationPhoto(conversation, me.userId);
  const peerUid = getConversationPeerUid(conversation, me.userId);

  const [text, setText] = useState("");
  const [replyTo, setReplyTo] = useState<ChatMessage | null>(null);
  const [editingMsg, setEditingMsg] = useState<ChatMessage | null>(null);
  const [pendingPastedImage, setPendingPastedImage] = useState<{
    name: string;
    base64: string;
    size: number;
  } | null>(null);
  const [activeMsgId, setActiveMsgId] = useState<string | null>(null);
  const [showEmoji, setShowEmoji] = useState(false);
  const [showSearch, setShowSearch] = useState(false);
  const [query, setQuery] = useState("");
  const [recording, setRecording] = useState(false);
  const [showAddMembers, setShowAddMembers] = useState(false);
  const [pickedUids, setPickedUids] = useState<string[]>([]);

  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const imgInputRef = useRef<HTMLInputElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const audioChunksRef = useRef<Blob[]>([]);
  const typingSentRef = useRef(false);
  const typingIdleTimerRef = useRef<number | null>(null);
  const focusScrollTimerRef = useRef<number | null>(null);
  const lastConvIdRef = useRef<string | null>(null);
  const convRef = useRef(conversation);
  convRef.current = conversation;

  const scheduleScroll = useCallback((behavior: ScrollBehavior = "auto") => {
    scheduleScrollToBottom(scrollContainerRef.current, behavior);
  }, []);

  const stopTypingNow = useCallback(() => {
    if (typingIdleTimerRef.current !== null) {
      window.clearTimeout(typingIdleTimerRef.current);
      typingIdleTimerRef.current = null;
    }
    if (typingSentRef.current) {
      typingSentRef.current = false;
      setTyping(convRef.current, me.userId, false).catch(() => {});
    }
  }, [me.userId]);

  const notifyTypingThrottled = useCallback(
    (hasContent: boolean) => {
      if (typingIdleTimerRef.current !== null) {
        window.clearTimeout(typingIdleTimerRef.current);
        typingIdleTimerRef.current = null;
      }
      if (!hasContent) {
        if (typingSentRef.current) {
          typingSentRef.current = false;
          setTyping(convRef.current, me.userId, false).catch(() => {});
        }
        return;
      }
      if (!typingSentRef.current) {
        typingSentRef.current = true;
        setTyping(convRef.current, me.userId, true).catch(() => {});
      }
      typingIdleTimerRef.current = window.setTimeout(() => {
        typingIdleTimerRef.current = null;
        if (typingSentRef.current) {
          typingSentRef.current = false;
          setTyping(convRef.current, me.userId, false).catch(() => {});
        }
      }, 2200);
    },
    [me.userId]
  );

  useEffect(() => {
    return () => {
      if (typingIdleTimerRef.current !== null) {
        window.clearTimeout(typingIdleTimerRef.current);
      }
      if (focusScrollTimerRef.current !== null) {
        window.clearTimeout(focusScrollTimerRef.current);
      }
    };
  }, []);

  useEffect(() => {
    const isConvSwitch = lastConvIdRef.current !== conversation.id;
    lastConvIdRef.current = conversation.id;
    typingSentRef.current = false;
    const rafId = scheduleScrollToBottom(
      scrollContainerRef.current,
      isConvSwitch ? "auto" : "smooth"
    );
    markConversationRead(conversation, me.userId, messages).catch(() => {});
    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
    };
  }, [messages.length, conversation.id]);

  const handleInputFocus = useCallback(() => {
    scheduleScroll("auto");
    if (focusScrollTimerRef.current !== null) {
      window.clearTimeout(focusScrollTimerRef.current);
    }
    focusScrollTimerRef.current = window.setTimeout(() => {
      scheduleScroll("auto");
    }, 240);
  }, [scheduleScroll]);

  const visibleMessages = useMemo(() => {
    const q = query.trim().toLowerCase();
    return messages.filter((m) => {
      if (m.deletedForUids.includes(me.userId)) return false;
      if (!q) return true;
      return (
        m.text.toLowerCase().includes(q) ||
        (m.mediaName || "").toLowerCase().includes(q) ||
        m.senderName.toLowerCase().includes(q)
      );
    });
  }, [messages, me.userId, query]);

  const handleToggleMsgActive = useCallback((id: string) => {
    setActiveMsgId((cur) => (cur === id ? null : id));
  }, []);

  const handleReplyMsg = useCallback((msg: ChatMessage) => {
    setEditingMsg(null);
    setReplyTo(msg);
    setActiveMsgId(null);
    inputRef.current?.focus();
  }, []);

  const handleEditMsg = useCallback((msg: ChatMessage) => {
    setPendingPastedImage(null);
    setReplyTo(null);
    setEditingMsg(msg);
    setText(msg.text);
    setActiveMsgId(null);
    inputRef.current?.focus();
  }, []);

  const handleDeleteForMe = useCallback(
    (msg: ChatMessage) => {
      deleteMessageForMe(convRef.current.id, msg, me.userId);
      setActiveMsgId(null);
    },
    [me.userId]
  );

  const handleDeleteForAll = useCallback((msg: ChatMessage) => {
    deleteMessageForEveryone(convRef.current.id, msg);
    setActiveMsgId(null);
  }, []);

  const peerForCall: PublicProfile | null = peerUid
    ? {
        id: peerUid,
        userId: peerUid,
        accountId: conversation.memberAccountIds[peerUid] || peerProfile?.accountId || "",
        displayName: title,
        displayNameLower: title.toLowerCase(),
        photoUrl: photo,
        online: peerProfile?.online || false,
      }
    : null;

  async function stagePastedImageFile(file: File) {
    const compressed = await compressImageFile(file);
    if (!compressed) {
      onNotify(t.fileTooLargeNotice);
      return;
    }
    setEditingMsg(null);
    setPendingPastedImage({
      name: file.name || `pasted_${Date.now()}.jpg`,
      base64: compressed.base64,
      size: compressed.size,
    });
    onNotify(t.imagePasted);
  }

  async function handlePasteEvent(e: React.ClipboardEvent) {
    const items = e.clipboardData?.items;
    if (!items) return;
    for (let i = 0; i < items.length; i++) {
      const item = items[i];
      if (item.type.startsWith("image/")) {
        const file = item.getAsFile();
        if (file) {
          e.preventDefault();
          await stagePastedImageFile(file);
          return;
        }
      }
    }
  }

  async function handlePasteButtonClick() {
    if (!navigator.clipboard || typeof navigator.clipboard.read !== "function") {
      onNotify(t.clipboardPasteHint);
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
          await stagePastedImageFile(file);
          return;
        }
      }
      onNotify(t.noImageInClipboard);
    } catch {
      onNotify(t.clipboardPasteHint);
    }
  }

  async function handleSendText() {
    const clean = text.trim();
    if (editingMsg) {
      if (!clean) return;
      const target = editingMsg;
      setEditingMsg(null);
      setText("");
      stopTypingNow();
      await editMessage(conversation, target, clean, me.userId);
      onNotify(t.messageEdited);
      return;
    }
    if (pendingPastedImage) {
      const img = pendingPastedImage;
      const currentReply = replyTo;
      setPendingPastedImage(null);
      setText("");
      setReplyTo(null);
      setShowEmoji(false);
      stopTypingNow();
      playSendMessage();
      scheduleScroll("smooth");
      await sendMessage({
        conversation,
        me,
        type: "image",
        text: clean || t.imageMessageLabel,
        mediaName: img.name,
        mediaMimeType: "image/jpeg",
        mediaSizeBytes: img.size,
        mediaDataBase64: img.base64,
        replyTo: currentReply,
      });
      return;
    }
    if (!clean) return;
    const currentReply = replyTo;
    setText("");
    setReplyTo(null);
    setShowEmoji(false);
    stopTypingNow();
    playSendMessage();
    scheduleScroll("smooth");
    await sendMessage({ conversation, me, type: "text", text: clean, replyTo: currentReply });
  }

  async function handleImagePicked(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    const compressed = await compressImageFile(file);
    if (!compressed) {
      onNotify(t.fileTooLargeNotice);
      return;
    }
    await sendMessage({
      conversation,
      me,
      type: "image",
      text: t.imageMessageLabel,
      mediaName: file.name,
      mediaMimeType: "image/jpeg",
      mediaSizeBytes: compressed.size,
      mediaDataBase64: compressed.base64,
      replyTo,
    });
    playSendMessage();
    setReplyTo(null);
  }

  async function handleFilePicked(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    if (file.size > 340000) {
      onNotify(t.fileTooLargeNotice);
      return;
    }
    const reader = new FileReader();
    reader.onload = async () => {
      const dataUrl = String(reader.result || "");
      const base64 = dataUrl.split(",")[1] || "";
      await sendMessage({
        conversation,
        me,
        type: "file",
        text: file.name,
        mediaName: file.name,
        mediaMimeType: file.type || "application/octet-stream",
        mediaSizeBytes: file.size,
        mediaDataBase64: base64,
        replyTo,
      });
      playSendMessage();
      setReplyTo(null);
    };
    reader.readAsDataURL(file);
  }

  async function toggleRecording() {
    if (recording) {
      mediaRecorderRef.current?.stop();
      setRecording(false);
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mr = new MediaRecorder(stream);
      audioChunksRef.current = [];
      mr.ondataavailable = (ev) => {
        if (ev.data.size > 0) audioChunksRef.current.push(ev.data);
      };
      mr.onstop = async () => {
        stream.getTracks().forEach((tr) => tr.stop());
        const blob = new Blob(audioChunksRef.current, { type: "audio/webm" });
        if (blob.size > 340000) {
          onNotify(t.fileTooLargeNotice);
          return;
        }
        const reader = new FileReader();
        reader.onload = async () => {
          const base64 = String(reader.result || "").split(",")[1] || "";
          await sendMessage({
            conversation,
            me,
            type: "voice",
            text: t.voiceMessageLabel,
            mediaName: `voice_${Date.now()}.webm`,
            mediaMimeType: "audio/webm",
            mediaSizeBytes: blob.size,
            mediaDataBase64: base64,
            replyTo,
          });
          playSendMessage();
          setReplyTo(null);
        };
        reader.readAsDataURL(blob);
      };
      mr.start();
      mediaRecorderRef.current = mr;
      setRecording(true);
    } catch {
      onNotify(t.cameraPermissionDenied);
    }
  }

  const typingOthers = conversation.typingUids.some((u) => u !== me.userId);
  const availableToAdd = friends.filter((f) => !conversation.memberUids.includes(f.userId));

  return (
    <div
      className="flex h-full min-h-0 flex-col overflow-hidden bg-[#F5F8F7] dark:bg-[#0B1412]"
      onPaste={handlePasteEvent}
    >
      {/* Header */}
      <header className="shrink-0 flex items-center gap-3 border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-4 py-3">
        <button
          onClick={onBack}
          className="md:hidden rounded-full p-2 hover:bg-slate-100 dark:hover:bg-[#1B2E29] transition"
          aria-label={t.close}
        >
          <ArrowRight className="h-5 w-5 ltr:rotate-180" />
        </button>
        <Avatar
          name={title}
          photoUrl={photo}
          size={42}
          online={isGroup ? undefined : peerProfile?.online || false}
          isGroup={isGroup}
        />
        <div className="flex-1 min-w-0">
          <div className="font-semibold truncate">{title}</div>
          <div className="text-xs text-slate-500 dark:text-slate-400">
            {typingOthers
              ? t.typingNow
              : isGroup
              ? t.membersCount(conversation.memberUids.length)
              : peerProfile?.online
              ? t.online
              : peerForCall?.accountId || t.offline}
          </div>
        </div>
        {!isGroup && peerForCall && (
          <>
            <button
              onClick={() => onStartCall("voice", peerForCall)}
              className="rounded-full p-2.5 text-[#096E5E] dark:text-[#43CFAF] hover:bg-[#D4F2EA] dark:hover:bg-[#144239] transition"
              aria-label={t.voiceCall}
            >
              <Phone className="h-5 w-5" />
            </button>
            <button
              onClick={() => onStartCall("video", peerForCall)}
              className="rounded-full p-2.5 text-[#096E5E] dark:text-[#43CFAF] hover:bg-[#D4F2EA] dark:hover:bg-[#144239] transition"
              aria-label={t.videoCall}
            >
              <Video className="h-5 w-5" />
            </button>
          </>
        )}
        <button
          onClick={onOpenWallpaper}
          className="rounded-full p-2.5 text-[#096E5E] dark:text-[#43CFAF] hover:bg-[#D4F2EA] dark:hover:bg-[#144239] transition"
          aria-label={t.chatWallpaperTitle}
          title={t.chatWallpaperTitle}
        >
          <Wallpaper className="h-5 w-5" />
        </button>
        <button
          onClick={() => setShowSearch((s) => !s)}
          className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29] transition"
          aria-label={t.searchInChatHint}
        >
          <Search className="h-5 w-5" />
        </button>
        {isGroup && (
          <>
            <button
              onClick={() => setShowAddMembers(true)}
              className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29] transition"
              aria-label={t.addMembers}
            >
              <UserPlus className="h-5 w-5" />
            </button>
            <button
              onClick={() => leaveGroup(conversation, me.userId).then(onBack)}
              className="rounded-full p-2.5 text-red-600 hover:bg-red-50 dark:hover:bg-red-950/40 transition"
              aria-label={t.leaveGroup}
            >
              <LogOut className="h-5 w-5" />
            </button>
          </>
        )}
      </header>

      {showSearch && (
        <div className="border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-4 py-2 flex items-center gap-2">
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={t.searchInChatHint}
            className="flex-1 rounded-full border border-slate-200 dark:border-slate-700 bg-transparent px-4 py-1.5 text-sm outline-none focus:border-[#096E5E]"
          />
          <button
            onClick={() => { setQuery(""); setShowSearch(false); }}
            className="rounded-full p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Messages */}
      <div
        ref={scrollContainerRef}
        className="messages-scroll flex-1 min-h-0 px-4 py-4 space-y-2.5"
        style={wallpaperStyleFor(wallpaper, isDark)}
      >
        {visibleMessages.length === 0 ? (
          <div className="flex h-full items-center justify-center">
            <span className="rounded-full bg-white/85 dark:bg-[#12201C]/85 px-5 py-2.5 text-sm text-slate-600 dark:text-slate-300 shadow-sm backdrop-blur-sm">
              {query ? t.emptySearchResults : t.noMessagesYet}
            </span>
          </div>
        ) : (
          visibleMessages.map((msg) => (
            <MessageBubble
              key={msg.id}
              msg={msg}
              isGroup={isGroup}
              myUid={me.userId}
              isActive={activeMsgId === msg.id}
              t={t}
              onToggleActive={handleToggleMsgActive}
              onReply={handleReplyMsg}
              onEdit={handleEditMsg}
              onDeleteForMe={handleDeleteForMe}
              onDeleteForEveryone={handleDeleteForAll}
            />
          ))
        )}
      </div>

      {/* Editing Bar */}
      {editingMsg && (
        <div className="flex items-center gap-2 border-t border-slate-200 dark:border-slate-800 bg-[#D4F2EA]/70 dark:bg-[#144239]/70 px-4 py-2 text-xs">
          <Pencil className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF] shrink-0" />
          <div className="flex-1 min-w-0">
            <span className="font-bold text-[#096E5E] dark:text-[#43CFAF]">{t.editingMessage}</span>
            <p className="truncate opacity-80">{editingMsg.text || editingMsg.mediaName}</p>
          </div>
          <button
            onClick={() => {
              setEditingMsg(null);
              setText("");
            }}
            className="rounded-full p-1 hover:bg-black/10 dark:hover:bg-white/10"
            aria-label={t.cancel}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Pasted Image Preview Bar */}
      {pendingPastedImage && (
        <div className="flex items-center gap-3 border-t border-slate-200 dark:border-slate-800 bg-[#D4F2EA]/50 dark:bg-[#144239]/50 px-4 py-2 text-xs">
          <img
            src={`data:image/jpeg;base64,${pendingPastedImage.base64}`}
            alt={pendingPastedImage.name}
            className="h-12 w-12 rounded-xl object-cover shrink-0 shadow-sm"
          />
          <div className="flex-1 min-w-0">
            <span className="font-bold text-[#096E5E] dark:text-[#43CFAF]">{t.imagePasted}</span>
            <p className="truncate opacity-80">{pendingPastedImage.name}</p>
          </div>
          <button
            onClick={() => setPendingPastedImage(null)}
            className="rounded-full p-1 hover:bg-black/10 dark:hover:bg-white/10"
            aria-label={t.cancel}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Reply Bar */}
      {replyTo && !editingMsg && (
        <div className="flex items-center gap-2 border-t border-slate-200 dark:border-slate-800 bg-[#EBF1EF] dark:bg-[#1B2E29] px-4 py-2 text-xs">
          <Reply className="h-4 w-4 text-[#096E5E] dark:text-[#43CFAF]" />
          <div className="flex-1 min-w-0">
            <span className="font-bold">{t.replyingTo}: {replyTo.senderName}</span>
            <p className="truncate opacity-80">{replyTo.text || replyTo.mediaName}</p>
          </div>
          <button onClick={() => setReplyTo(null)}><X className="h-4 w-4" /></button>
        </div>
      )}

      {/* Emoji Bar */}
      {showEmoji && (
        <div className="flex items-center gap-1 overflow-x-auto border-t border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-3 py-2">
          {QUICK_EMOJIS.map((emoji) => (
            <button
              key={emoji}
              onClick={() => setText((prev) => prev + emoji)}
              className="h-10 w-10 shrink-0 rounded-full text-xl hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
            >
              {emoji}
            </button>
          ))}
        </div>
      )}

      {/* Composer */}
      <div className="sticky bottom-0 z-20 shrink-0 composer-safe-bottom border-t border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] px-3 pt-2.5 flex items-center gap-1.5">
        <input ref={imgInputRef} type="file" accept="image/*" className="hidden" onChange={handleImagePicked} />
        <input ref={fileInputRef} type="file" accept=".pdf,.txt,.doc,.docx" className="hidden" onChange={handleFilePicked} />

        <button onClick={() => setShowEmoji((e) => !e)} className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label="Emoji">
          <Smile className="h-5 w-5 text-slate-500" />
        </button>
        <button onClick={() => imgInputRef.current?.click()} className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label={t.attachImage} title={t.attachImage}>
          <ImageIcon className="h-5 w-5 text-slate-500" />
        </button>
        <button onClick={handlePasteButtonClick} className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label={t.pasteImage} title={t.pasteImage}>
          <ClipboardPaste className="h-5 w-5 text-slate-500" />
        </button>
        <button onClick={() => fileInputRef.current?.click()} className="rounded-full p-2.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label={t.attachFile} title={t.attachFile}>
          <Paperclip className="h-5 w-5 text-slate-500" />
        </button>

        <input
          ref={inputRef}
          value={text}
          onFocus={handleInputFocus}
          onChange={(e) => {
            const val = e.target.value;
            setText(val);
            notifyTypingThrottled(val.trim().length > 0);
          }}
          onPaste={handlePasteEvent}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey) {
              e.preventDefault();
              handleSendText();
            } else if (e.key === "Escape" && editingMsg) {
              setEditingMsg(null);
              setText("");
            }
          }}
          placeholder={
            editingMsg
              ? t.editingMessage
              : pendingPastedImage
              ? t.addCaptionHint
              : recording
              ? t.recordingVoice
              : t.typeMessageHint
          }
          className="flex-1 min-w-0 rounded-full border border-slate-200 dark:border-slate-700 bg-[#F5F8F7] dark:bg-[#0B1412] px-4 py-2.5 text-sm outline-none focus:border-[#096E5E]"
        />

        {text.trim() || pendingPastedImage ? (
          <button
            onClick={handleSendText}
            className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[#096E5E] text-white hover:bg-[#075347] transition"
            aria-label={editingMsg ? t.save : t.send}
            title={editingMsg ? t.save : t.send}
          >
            {editingMsg ? <Check className="h-5 w-5" /> : <Send className="h-5 w-5" />}
          </button>
        ) : (
          <button
            onClick={toggleRecording}
            className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full ${
              recording ? "bg-red-600 text-white" : "bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]"
            }`}
            aria-label={t.recordVoice}
          >
            {recording ? <Square className="h-4 w-4" /> : <Mic className="h-5 w-5" />}
          </button>
        )}
      </div>

      {showAddMembers && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm rounded-3xl bg-white dark:bg-[#12201C] p-6 space-y-4">
            <h3 className="text-lg font-bold">{t.addMembers}</h3>
            {availableToAdd.length === 0 ? (
              <p className="text-sm text-slate-500">{t.noFriendsToAdd}</p>
            ) : (
              <div className="space-y-2 max-h-60 overflow-y-auto">
                {availableToAdd.map((f) => {
                  const checked = pickedUids.includes(f.userId);
                  return (
                    <label key={f.userId} className="flex items-center gap-2 cursor-pointer">
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() =>
                          setPickedUids((prev) =>
                            checked ? prev.filter((id) => id !== f.userId) : [...prev, f.userId]
                          )
                        }
                      />
                      <span className="text-sm">{f.displayName}</span>
                    </label>
                  );
                })}
              </div>
            )}
            <div className="flex justify-end gap-2">
              <button onClick={() => setShowAddMembers(false)} className="rounded-full px-4 py-2 text-sm hover:bg-slate-100 dark:hover:bg-[#1B2E29]">{t.cancel}</button>
              <button
                disabled={pickedUids.length === 0}
                onClick={async () => {
                  const picked = availableToAdd.filter((f) => pickedUids.includes(f.userId));
                  await addGroupMembers(conversation, picked);
                  setPickedUids([]);
                  setShowAddMembers(false);
                }}
                className="rounded-full bg-[#096E5E] text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
              >
                {t.save}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
