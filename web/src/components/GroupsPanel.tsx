import React, { useState } from "react";
import { Plus, Users, X } from "lucide-react";
import type { Conversation, PublicProfile } from "../types";
import type { Strings } from "../i18n/translations";
import { Avatar } from "./Avatar";

interface GroupsPanelProps {
  t: Strings;
  groups: Conversation[];
  friends: PublicProfile[];
  selectedConvId: string | null;
  onSelectGroup: (convId: string) => void;
  onCreateGroup: (title: string, members: PublicProfile[]) => Promise<void>;
}

export const GroupsPanel: React.FC<GroupsPanelProps> = ({
  t,
  groups,
  friends,
  selectedConvId,
  onSelectGroup,
  onCreateGroup,
}) => {
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState("");
  const [pickedUids, setPickedUids] = useState<string[]>([]);
  const [creating, setCreating] = useState(false);

  async function handleSubmit() {
    if (!title.trim() || pickedUids.length === 0) return;
    setCreating(true);
    try {
      const members = friends.filter((f) => pickedUids.includes(f.userId));
      await onCreateGroup(title.trim(), members);
      setTitle("");
      setPickedUids([]);
      setOpen(false);
    } finally {
      setCreating(false);
    }
  }

  return (
    <div className="space-y-4 p-4">
      <div className="flex items-center justify-between">
        <h2 className="text-sm font-bold text-slate-600 dark:text-slate-300">
          {t.tabGroups} ({groups.length})
        </h2>
        <button
          onClick={() => setOpen(true)}
          className="flex items-center gap-1.5 rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-4 py-2 text-xs font-semibold shadow-sm transition"
        >
          <Plus className="h-4 w-4" />
          <span>{t.newGroup}</span>
        </button>
      </div>

      {groups.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-slate-300 dark:border-slate-700 py-12 px-5 text-center space-y-3">
          <div className="flex h-14 w-14 items-center justify-center rounded-full bg-[#D4F2EA] dark:bg-[#144239] text-[#096E5E] dark:text-[#43CFAF]">
            <Users className="h-7 w-7" />
          </div>
          <div className="font-semibold">{t.groupsEmptyTitle}</div>
          <p className="text-xs text-slate-500 max-w-xs leading-relaxed">{t.groupsEmptySubtitle}</p>
        </div>
      ) : (
        <div className="space-y-2">
          {groups.map((grp) => {
            const active = grp.id === selectedConvId;
            return (
              <button
                key={grp.id}
                onClick={() => onSelectGroup(grp.id)}
                className={`flex w-full items-center gap-3 rounded-2xl border p-3 text-start transition ${
                  active
                    ? "border-[#096E5E]/40 bg-[#D4F2EA]/50 dark:bg-[#144239]/50"
                    : "border-slate-200 dark:border-slate-800 bg-white dark:bg-[#12201C] hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
                }`}
              >
                <Avatar name={grp.title || "G"} photoUrl={grp.photoUrl} size={44} isGroup />
                <div className="min-w-0 flex-1">
                  <div className="truncate font-semibold text-sm">{grp.title || t.tabGroups}</div>
                  <div className="text-xs text-slate-500 truncate">
                    {grp.lastMessageText || t.membersCount(grp.memberUids.length)}
                  </div>
                </div>
                <span className="rounded-full bg-slate-100 dark:bg-slate-800 px-2.5 py-0.5 text-[11px] text-slate-500">
                  {grp.memberUids.length}
                </span>
              </button>
            );
          })}
        </div>
      )}

      {open && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-3xl bg-white dark:bg-[#12201C] p-6 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold">{t.createGroup}</h3>
              <button onClick={() => setOpen(false)} className="rounded-full p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]" aria-label={t.close}>
                <X className="h-5 w-5" />
              </button>
            </div>
            <input
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder={t.groupNameHint}
              className="w-full rounded-full border border-slate-200 dark:border-slate-700 bg-transparent px-4 py-2.5 text-sm outline-none focus:border-[#096E5E]"
            />
            <div className="text-xs font-semibold text-slate-500">{t.selectMembers}</div>
            {friends.length === 0 ? (
              <p className="text-sm text-slate-500 py-2">{t.noFriendsToAdd}</p>
            ) : (
              <div className="max-h-56 space-y-2 overflow-y-auto">
                {friends.map((f) => {
                  const checked = pickedUids.includes(f.userId);
                  return (
                    <label
                      key={f.userId}
                      className="flex items-center gap-3 rounded-xl border border-slate-200 dark:border-slate-800 px-3 py-2 cursor-pointer hover:bg-slate-50 dark:hover:bg-[#1B2E29]"
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() =>
                          setPickedUids((prev) =>
                            checked ? prev.filter((id) => id !== f.userId) : [...prev, f.userId]
                          )
                        }
                      />
                      <Avatar name={f.displayName} photoUrl={f.photoUrl} size={32} online={f.online} />
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-sm font-medium">{f.displayName}</div>
                        <div className="text-[11px] text-slate-500">{f.accountId}</div>
                      </div>
                    </label>
                  );
                })}
              </div>
            )}
            <div className="flex justify-end gap-2 pt-1">
              <button onClick={() => setOpen(false)} className="rounded-full px-4 py-2 text-sm hover:bg-slate-100 dark:hover:bg-[#1B2E29]">
                {t.cancel}
              </button>
              <button
                disabled={creating || !title.trim() || pickedUids.length === 0}
                onClick={handleSubmit}
                className="rounded-full bg-[#096E5E] hover:bg-[#075347] text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
              >
                {t.createGroup}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
