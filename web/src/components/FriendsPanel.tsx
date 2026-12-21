import React, { useState } from "react";
import {
  Check,
  CheckCheck,
  Inbox,
  MessageSquare,
  QrCode,
  Search,
  UserPlus,
  Users,
  X,
} from "lucide-react";
import type { FriendRequest, PublicProfile, UserPrivate } from "../types";
import type { Strings } from "../i18n/translations";
import { Avatar } from "./Avatar";

interface FriendsQueueProps {
  t: Strings;
  incomingRequests: FriendRequest[];
  onRespondRequest: (requestId: string, accept: boolean) => Promise<void>;
  onAcceptAll?: () => Promise<void>;
}

/**
 * Reusable Futuristic Aurora Glass Friend Requests Acceptance Queue.
 * Used inline in FriendsPanel and inside the global quick-access modal.
 */
export const FriendRequestsQueueCard: React.FC<FriendsQueueProps> = ({
  t,
  incomingRequests,
  onRespondRequest,
  onAcceptAll,
}) => {
  const [busyId, setBusyId] = useState<string | null>(null);
  const [acceptingAll, setAcceptingAll] = useState(false);
  const hasRequests = incomingRequests.length > 0;

  return (
    <section
      className={`glass-card rounded-3xl p-4 space-y-3 transition ${
        hasRequests
          ? "ring-1 ring-[#00997E]/40 dark:ring-[#00E5B4]/45 shadow-lg shadow-[#00E5B4]/10"
          : ""
      }`}
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="aurora-gradient-btn flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white">
            <UserPlus className="h-5 w-5" />
          </div>
          <div className="flex items-center gap-2 min-w-0">
            <h3 className="truncate text-sm font-bold">{t.friendRequestsQueueTitle}</h3>
            <span
              className={`flex h-6 min-w-[24px] items-center justify-center rounded-full px-2 text-xs font-extrabold ${
                hasRequests
                  ? "aurora-gradient-btn text-white"
                  : "bg-slate-200/80 text-slate-600 dark:bg-slate-800 dark:text-slate-300"
              }`}
            >
              {incomingRequests.length}
            </span>
          </div>
        </div>

        {incomingRequests.length > 1 && onAcceptAll && (
          <button
            disabled={acceptingAll}
            onClick={async () => {
              setAcceptingAll(true);
              try {
                await onAcceptAll();
              } finally {
                setAcceptingAll(false);
              }
            }}
            className="aurora-gradient-btn flex shrink-0 items-center gap-1.5 rounded-full px-4 py-2 text-xs font-bold text-white transition hover:brightness-110 active:scale-95 disabled:opacity-50"
          >
            <CheckCheck className="h-4 w-4" />
            <span>{t.acceptAll}</span>
          </button>
        )}
      </div>

      {!hasRequests ? (
        <div className="flex items-center justify-center gap-2.5 rounded-2xl border border-dashed border-[#007B68]/25 dark:border-[#00E5B4]/25 bg-white/40 dark:bg-[#050B0D]/40 px-4 py-5 text-center text-xs text-slate-500 dark:text-[#8FB8B5]">
          <Inbox className="h-5 w-5 text-[#007B68]/70 dark:text-[#00E5B4]/70 shrink-0" />
          <span>{t.noIncomingRequests}</span>
        </div>
      ) : (
        <div className="space-y-2.5">
          {incomingRequests.map((req) => (
            <div
              key={req.id}
              className="flex items-center gap-3 rounded-2xl border border-[#007B68]/15 dark:border-[#00E5B4]/20 bg-white/80 dark:bg-[#0A171B]/80 p-3 backdrop-blur-md transition hover:border-[#00E5B4]/45"
            >
              <Avatar name={req.fromName} photoUrl={req.fromPhotoUrl} size={44} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-bold text-sm">{req.fromName}</div>
                <div className="text-xs font-medium text-[#007B68] dark:text-[#00E5B4]">
                  {req.fromAccountId}
                </div>
              </div>
              <div className="flex items-center gap-2 shrink-0">
                <button
                  disabled={busyId === req.id || acceptingAll}
                  onClick={async () => {
                    setBusyId(req.id);
                    await onRespondRequest(req.id, false);
                    setBusyId(null);
                  }}
                  className="aurora-danger-circle flex h-11 w-11 items-center justify-center rounded-full transition hover:scale-105 active:scale-95 disabled:opacity-50"
                  aria-label={t.decline}
                  title={t.decline}
                >
                  <X className="h-5 w-5" />
                </button>
                <button
                  disabled={busyId === req.id || acceptingAll}
                  onClick={async () => {
                    setBusyId(req.id);
                    await onRespondRequest(req.id, true);
                    setBusyId(null);
                  }}
                  className="aurora-gradient-btn flex h-11 w-11 items-center justify-center rounded-full text-white transition hover:scale-105 hover:brightness-110 active:scale-95 disabled:opacity-50"
                  aria-label={t.accept}
                  title={t.accept}
                >
                  <Check className="h-5 w-5" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  );
};

interface FriendsPanelProps {
  t: Strings;
  me: UserPrivate;
  searchQuery: string;
  onSearchQueryChange: (q: string) => void;
  searching: boolean;
  searchResults: PublicProfile[] | null;
  onSearch: () => void;
  onOpenScanner: () => void;
  incomingRequests: FriendRequest[];
  outgoingRequests: FriendRequest[];
  friends: PublicProfile[];
  allRequests: FriendRequest[];
  onSendRequest: (target: PublicProfile) => Promise<void>;
  onRespondRequest: (requestId: string, accept: boolean) => Promise<void>;
  onAcceptAllRequests?: () => Promise<void>;
  onStartChat: (friend: PublicProfile) => Promise<void>;
}

export const FriendsPanel: React.FC<FriendsPanelProps> = ({
  t,
  me,
  searchQuery,
  onSearchQueryChange,
  searching,
  searchResults,
  onSearch,
  onOpenScanner,
  incomingRequests,
  outgoingRequests,
  friends,
  allRequests,
  onSendRequest,
  onRespondRequest,
  onAcceptAllRequests,
  onStartChat,
}) => {
  const [busyId, setBusyId] = useState<string | null>(null);

  function getRelation(uid: string): "self" | "friend" | "pending_out" | "pending_in" | "none" {
    if (uid === me.userId) return "self";
    if (friends.some((f) => f.userId === uid)) return "friend";
    if (outgoingRequests.some((r) => r.toUid === uid)) return "pending_out";
    if (incomingRequests.some((r) => r.fromUid === uid)) return "pending_in";
    const accepted = allRequests.find(
      (r) =>
        r.status === "accepted" &&
        ((r.fromUid === me.userId && r.toUid === uid) ||
          (r.toUid === me.userId && r.fromUid === uid))
    );
    if (accepted) return "friend";
    return "none";
  }

  return (
    <div className="space-y-4 p-4">
      {/* Futuristic Glass Search & QR Bar */}
      <div className="glass-card rounded-3xl p-3 space-y-2.5">
        <div className="relative">
          <Search className="pointer-events-none absolute start-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#007B68] dark:text-[#00E5B4]" />
          <input
            value={searchQuery}
            onChange={(e) => onSearchQueryChange(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") onSearch();
            }}
            placeholder={t.searchFriendHint}
            className="w-full rounded-full border border-[#007B68]/20 dark:border-[#00E5B4]/25 bg-white/80 dark:bg-[#050B0D]/60 ps-10 pe-4 py-2.5 text-sm outline-none focus:border-[#00997E] dark:focus:border-[#00E5B4] transition"
          />
        </div>
        <div className="flex items-center gap-2">
          <button
            onClick={onSearch}
            disabled={searching || !searchQuery.trim()}
            className="aurora-gradient-btn flex-1 rounded-full text-white px-5 py-2.5 text-sm font-bold disabled:opacity-50 transition hover:brightness-110 active:scale-[0.98]"
          >
            {t.searchButton}
          </button>
          <button
            onClick={onOpenScanner}
            className="flex h-11 shrink-0 items-center justify-center gap-1.5 rounded-full border border-[#007B68]/25 dark:border-[#00E5B4]/30 bg-white/70 dark:bg-[#10242A]/80 px-4 text-xs font-bold text-[#007B68] dark:text-[#00E5B4] hover:brightness-105 transition active:scale-95"
            aria-label={t.scanQrCta}
            title={t.scanQrCta}
          >
            <QrCode className="h-4 w-4" />
            <span>{t.scanQrCta}</span>
          </button>
        </div>
      </div>

      {/* Search Results */}
      {searchResults !== null && (
        <section className="space-y-2">
          {searchResults.length === 0 ? (
            <div className="glass-card rounded-2xl p-4 text-center text-sm text-slate-500 dark:text-[#8FB8B5]">
              {t.userNotFound}
            </div>
          ) : (
            searchResults.map((user) => {
              const rel = getRelation(user.userId);
              const incomingReq = incomingRequests.find((r) => r.fromUid === user.userId);
              return (
                <div
                  key={user.userId}
                  className="glass-card flex items-center gap-3 rounded-3xl p-3"
                >
                  <Avatar name={user.displayName} photoUrl={user.photoUrl} size={44} online={user.online} />
                  <div className="min-w-0 flex-1">
                    <div className="truncate font-bold text-sm">{user.displayName}</div>
                    <div className="text-xs font-medium text-[#007B68] dark:text-[#00E5B4]">
                      {user.accountId}
                    </div>
                  </div>
                  {rel === "self" ? (
                    <span className="text-xs text-slate-400">{t.cannotAddSelf}</span>
                  ) : rel === "friend" ? (
                    <button
                      onClick={() => onStartChat(user)}
                      className="rounded-full bg-[#D0F7EE] dark:bg-[#0A3A35] border border-[#007B68]/25 dark:border-[#00E5B4]/30 text-[#007B68] dark:text-[#00E5B4] px-4 py-2 text-xs font-bold transition hover:scale-105"
                    >
                      {t.chatNow}
                    </button>
                  ) : rel === "pending_out" ? (
                    <span className="rounded-full bg-slate-200/70 dark:bg-slate-800 px-3.5 py-1.5 text-xs font-semibold text-slate-600 dark:text-slate-300">
                      {t.pendingLabel}
                    </span>
                  ) : rel === "pending_in" && incomingReq ? (
                    <button
                      disabled={busyId === incomingReq.id}
                      onClick={async () => {
                        setBusyId(incomingReq.id);
                        await onRespondRequest(incomingReq.id, true);
                        setBusyId(null);
                      }}
                      className="aurora-gradient-btn rounded-full text-white px-4 py-2 text-xs font-bold transition hover:scale-105"
                    >
                      {t.accept}
                    </button>
                  ) : (
                    <button
                      disabled={busyId === user.userId}
                      onClick={async () => {
                        setBusyId(user.userId);
                        await onSendRequest(user);
                        setBusyId(null);
                      }}
                      className="aurora-gradient-btn flex items-center gap-1.5 rounded-full text-white px-4 py-2 text-xs font-bold disabled:opacity-50 transition hover:scale-105"
                    >
                      <UserPlus className="h-3.5 w-3.5" />
                      <span>{t.addFriendCta}</span>
                    </button>
                  )}
                </div>
              );
            })
          )}
        </section>
      )}

      {/* Always-Visible Futuristic Friend Requests Acceptance Queue */}
      <FriendRequestsQueueCard
        t={t}
        incomingRequests={incomingRequests}
        onRespondRequest={onRespondRequest}
        onAcceptAll={onAcceptAllRequests}
      />

      {/* Outgoing Requests */}
      {outgoingRequests.length > 0 && (
        <section className="space-y-2">
          <h3 className="px-1 text-xs font-bold uppercase tracking-wide text-slate-500 dark:text-[#8FB8B5]">
            {t.outgoingRequests} ({outgoingRequests.length})
          </h3>
          {outgoingRequests.map((req) => (
            <div
              key={req.id}
              className="glass-card flex items-center gap-3 rounded-3xl p-3 opacity-90"
            >
              <Avatar name={req.toName} photoUrl={req.toPhotoUrl} size={40} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold text-sm">{req.toName}</div>
                <div className="text-xs text-slate-500 dark:text-[#8FB8B5]">{req.toAccountId}</div>
              </div>
              <span className="rounded-full bg-slate-200/70 dark:bg-[#10242A] border border-slate-300/60 dark:border-[#00E5B4]/20 px-3 py-1 text-xs font-semibold text-slate-600 dark:text-[#8FB8B5]">
                {t.pendingLabel}
              </span>
            </div>
          ))}
        </section>
      )}

      {/* Accepted Friends */}
      <section className="space-y-2.5">
        <div className="flex items-center gap-2 px-1">
          <h3 className="text-xs font-bold uppercase tracking-wide text-slate-600 dark:text-[#8FB8B5]">
            {t.myFriends}
          </h3>
          <span className="flex h-5 min-w-[20px] items-center justify-center rounded-full bg-[#D0F7EE] dark:bg-[#0A3A35] px-1.5 text-[11px] font-bold text-[#007B68] dark:text-[#00E5B4]">
            {friends.length}
          </span>
        </div>
        {friends.length === 0 ? (
          <div className="glass-card flex flex-col items-center justify-center rounded-3xl border-dashed py-10 px-5 text-center space-y-3">
            <div className="aurora-gradient-btn flex h-14 w-14 items-center justify-center rounded-full text-white">
              <Users className="h-7 w-7" />
            </div>
            <div className="font-bold">{t.friendsEmptyTitle}</div>
            <p className="text-xs text-slate-500 dark:text-[#8FB8B5] max-w-xs leading-relaxed">
              {t.friendsEmptySubtitle}
            </p>
            <button
              onClick={onOpenScanner}
              className="flex items-center gap-2 rounded-full border border-[#007B68]/40 dark:border-[#00E5B4]/45 text-[#007B68] dark:text-[#00E5B4] px-5 py-2.5 text-xs font-bold hover:bg-[#D0F7EE]/50 dark:hover:bg-[#0A3A35]/50 transition"
            >
              <QrCode className="h-4 w-4" />
              <span>{t.scanQrCta}</span>
            </button>
          </div>
        ) : (
          friends.map((friend) => (
            <div
              key={friend.userId}
              className="glass-card flex items-center gap-3 rounded-3xl p-3"
            >
              <Avatar name={friend.displayName} photoUrl={friend.photoUrl} size={46} online={friend.online} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-bold text-sm">{friend.displayName}</div>
                <div className="text-xs font-medium text-[#007B68] dark:text-[#00E5B4]">
                  {friend.online ? t.online : friend.accountId}
                </div>
              </div>
              <button
                onClick={() => onStartChat(friend)}
                className="aurora-gradient-btn flex items-center gap-1.5 rounded-full text-white px-4 py-2 text-xs font-bold transition hover:scale-105 active:scale-95"
              >
                <MessageSquare className="h-3.5 w-3.5" />
                <span>{t.chatNow}</span>
              </button>
            </div>
          ))
        )}
      </section>
    </div>
  );
};
