import React, { useState } from "react";
import {
  Check,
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
      {/* Search & QR */}
      <div className="flex items-center gap-2">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            value={searchQuery}
            onChange={(e) => onSearchQueryChange(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") onSearch();
            }}
            placeholder={t.searchFriendHint}
            className="w-full rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] ps-9 pe-4 py-2.5 text-sm outline-none focus:border-[#096E5E]"
          />
        </div>
        <button
          onClick={onSearch}
          disabled={searching || !searchQuery.trim()}
          className="rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50 transition shadow-sm"
        >
          {t.searchButton}
        </button>
        <button
          onClick={onOpenScanner}
          className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#12201C] text-[#096E5E] dark:text-[#43CFAF] hover:bg-[#D4F2EA] dark:hover:bg-[#144239] transition"
          aria-label={t.scanQrCta}
          title={t.scanQrCta}
        >
          <QrCode className="h-5 w-5" />
        </button>
      </div>

      {/* Search Results */}
      {searchResults !== null && (
        <section className="space-y-2">
          {searchResults.length === 0 ? (
            <div className="rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] p-4 text-center text-sm text-slate-500">
              {t.userNotFound}
            </div>
          ) : (
            searchResults.map((user) => {
              const rel = getRelation(user.userId);
              const incomingReq = incomingRequests.find((r) => r.fromUid === user.userId);
              return (
                <div
                  key={user.userId}
                  className="flex items-center gap-3 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] p-3"
                >
                  <Avatar name={user.displayName} photoUrl={user.photoUrl} size={44} online={user.online} />
                  <div className="min-w-0 flex-1">
                    <div className="truncate font-semibold text-sm">{user.displayName}</div>
                    <div className="text-xs text-slate-500">{user.accountId}</div>
                  </div>
                  {rel === "self" ? (
                    <span className="text-xs text-slate-400">{t.cannotAddSelf}</span>
                  ) : rel === "friend" ? (
                    <button
                      onClick={() => onStartChat(user)}
                      className="rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF] px-3.5 py-1.5 text-xs font-semibold"
                    >
                      {t.chatNow}
                    </button>
                  ) : rel === "pending_out" ? (
                    <span className="rounded-full bg-slate-100 dark:bg-slate-800 px-3 py-1.5 text-xs text-slate-500">
                      {t.pendingLabel}
                    </span>
                  ) : rel === "pending_in" && incomingReq ? (
                    <div className="flex items-center gap-1.5">
                      <button
                        disabled={busyId === incomingReq.id}
                        onClick={async () => {
                          setBusyId(incomingReq.id);
                          await onRespondRequest(incomingReq.id, true);
                          setBusyId(null);
                        }}
                        className="rounded-full bg-[#096E5E] text-white px-3.5 py-1.5 text-xs font-semibold"
                      >
                        {t.accept}
                      </button>
                    </div>
                  ) : (
                    <button
                      disabled={busyId === user.userId}
                      onClick={async () => {
                        setBusyId(user.userId);
                        await onSendRequest(user);
                        setBusyId(null);
                      }}
                      className="flex items-center gap-1.5 rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-3.5 py-1.5 text-xs font-semibold disabled:opacity-50"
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

      {/* Incoming Requests */}
      {incomingRequests.length > 0 && (
        <section className="space-y-2">
          <h3 className="text-xs font-bold uppercase tracking-wide text-[#096E5E] dark:text-[#43CFAF]">
            {t.incomingRequests} ({incomingRequests.length})
          </h3>
          {incomingRequests.map((req) => (
            <div
              key={req.id}
              className="flex items-center gap-3 rounded-2xl border border-[#096E5E]/25 bg-[#D4F2EA]/40 dark:bg-[#144239]/40 p-3"
            >
              <Avatar name={req.fromName} photoUrl={req.fromPhotoUrl} size={42} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold text-sm">{req.fromName}</div>
                <div className="text-xs text-slate-500">{req.fromAccountId}</div>
              </div>
              <button
                disabled={busyId === req.id}
                onClick={async () => {
                  setBusyId(req.id);
                  await onRespondRequest(req.id, true);
                  setBusyId(null);
                }}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-[#096E5E] text-white hover:bg-[#075347]"
                aria-label={t.accept}
              >
                <Check className="h-4 w-4" />
              </button>
              <button
                disabled={busyId === req.id}
                onClick={async () => {
                  setBusyId(req.id);
                  await onRespondRequest(req.id, false);
                  setBusyId(null);
                }}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-red-500/15 text-red-600 dark:text-red-400 hover:bg-red-500/25"
                aria-label={t.decline}
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          ))}
        </section>
      )}

      {/* Outgoing Requests */}
      {outgoingRequests.length > 0 && (
        <section className="space-y-2">
          <h3 className="text-xs font-bold uppercase tracking-wide text-slate-500">
            {t.outgoingRequests} ({outgoingRequests.length})
          </h3>
          {outgoingRequests.map((req) => (
            <div
              key={req.id}
              className="flex items-center gap-3 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] p-3"
            >
              <Avatar name={req.toName} photoUrl={req.toPhotoUrl} size={40} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold text-sm">{req.toName}</div>
                <div className="text-xs text-slate-500">{req.toAccountId}</div>
              </div>
              <span className="rounded-full bg-slate-100 dark:bg-slate-800 px-3 py-1 text-xs text-slate-500">
                {t.pendingLabel}
              </span>
            </div>
          ))}
        </section>
      )}

      {/* Accepted Friends */}
      <section className="space-y-2">
        <h3 className="text-xs font-bold uppercase tracking-wide text-slate-500">
          {t.myFriends} ({friends.length})
        </h3>
        {friends.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-slate-300 dark:border-slate-700 py-10 px-5 text-center space-y-3">
            <div className="flex h-14 w-14 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
              <Users className="h-7 w-7" />
            </div>
            <div className="font-semibold">{t.friendsEmptyTitle}</div>
            <p className="text-xs text-slate-500 max-w-xs leading-relaxed">{t.friendsEmptySubtitle}</p>
            <button
              onClick={onOpenScanner}
              className="flex items-center gap-2 rounded-full border border-[#096E5E] text-[#096E5E] dark:text-[#43CFAF] dark:border-[#43CFAF] px-5 py-2 text-xs font-semibold hover:bg-[#D4F2EA]/50 dark:hover:bg-[#144239]/50 transition"
            >
              <QrCode className="h-4 w-4" />
              <span>{t.scanQrCta}</span>
            </button>
          </div>
        ) : (
          friends.map((friend) => (
            <div
              key={friend.userId}
              className="flex items-center gap-3 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] p-3"
            >
              <Avatar name={friend.displayName} photoUrl={friend.photoUrl} size={44} online={friend.online} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold text-sm">{friend.displayName}</div>
                <div className="text-xs text-slate-500">
                  {friend.online ? t.online : friend.accountId}
                </div>
              </div>
              <button
                onClick={() => onStartChat(friend)}
                className="flex items-center gap-1.5 rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-3.5 py-2 text-xs font-semibold transition"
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
