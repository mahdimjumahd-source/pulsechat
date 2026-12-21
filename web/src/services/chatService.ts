import {
  arrayUnion,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  query,
  serverTimestamp,
  updateDoc,
  where,
  writeBatch,
  setDoc,
  type Unsubscribe,
} from "firebase/firestore";
import { db } from "../firebase";
import type {
  AppLanguageCode,
  CallSession,
  ChatMessage,
  Conversation,
  FriendRequest,
  PublicProfile,
  ThemeMode,
  UserPrivate,
} from "../types";

type FirestoreOp = "get" | "list" | "create" | "update" | "delete" | "write";

const ACCOUNT_ID_REGEX = /^PX-\d{6}$/;

function logFirestoreError(err: unknown, op: FirestoreOp, path: string): void {
  const errorObj = err as { code?: string; message?: string } | null;
  const code = errorObj?.code || "unknown";
  const message = errorObj?.message || String(err);
  const collectionName = path.split("/")[0] || path;
  console.error(
    `[Firestore ${code}] collection=${collectionName} op=${op} path=${path} message=${message}`,
    { code, collection: collectionName, operation: op, path, message }
  );
}

function requireDb() {
  if (!db) throw new Error("Firebase is not configured");
  return db;
}

function randomAccountId(): string {
  const num = Math.floor(100000 + Math.random() * 900000);
  return `PX-${num}`;
}

export function parseAccountId(raw: string): string | null {
  const m = raw.trim().toUpperCase().match(/PX-\d{6}/);
  return m ? m[0] : null;
}

export function inviteLinkFor(accountId: string): string {
  return `${window.location.origin}/?add=${accountId}`;
}

export function directConversationId(a: string, b: string): string {
  return `dm_${[a, b].sort().join("_")}`;
}

export function friendRequestId(a: string, b: string): string {
  return [a, b].sort().join("_");
}

export async function ensureUserProfile(params: {
  uid: string;
  displayName: string;
  email: string;
  photoUrl?: string;
  language: AppLanguageCode;
  themeMode: ThemeMode;
}): Promise<UserPrivate> {
  let currentOp: FirestoreOp = "get";
  let currentPath = `users/${params.uid}`;
  try {
    const database = requireDb();
    const userRef = doc(database, "users", params.uid);
    const profileRef = doc(database, "profiles", params.uid);

    const existingSnap = await getDoc(userRef);
    if (existingSnap.exists()) {
      const data = existingSnap.data() as Omit<UserPrivate, "id">;
      if (data.accountId) {
        currentOp = "get";
        currentPath = `profiles/${params.uid}`;
        const pSnap = await getDoc(profileRef);
        const safeName = (data.displayName || params.displayName || "PulseChat User").slice(0, 80);
        const safePhoto = (params.photoUrl || data.photoUrl || "").slice(0, 600);
        if (!pSnap.exists()) {
          const payload: Record<string, unknown> = {
            userId: params.uid,
            accountId: data.accountId,
            displayName: safeName,
            displayNameLower: safeName.toLowerCase(),
            online: true,
            lastSeen: serverTimestamp(),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          };
          if (safePhoto) payload.photoUrl = safePhoto;
          currentOp = "create";
          await setDoc(profileRef, payload);
        } else {
          const upd: Record<string, unknown> = {
            online: true,
            lastSeen: serverTimestamp(),
            updatedAt: serverTimestamp(),
          };
          if (safePhoto) upd.photoUrl = safePhoto;
          currentOp = "update";
          await updateDoc(profileRef, upd);
        }
        return { id: existingSnap.id, ...data };
      }
    }

    let accountId = randomAccountId();
    for (let i = 0; i < 10; i++) {
      const candidate = randomAccountId();
      currentOp = "get";
      currentPath = `accountIds/${candidate}`;
      const idSnap = await getDoc(doc(database, "accountIds", candidate));
      if (!idSnap.exists()) {
        accountId = candidate;
        break;
      }
    }

    const safeName = (params.displayName || "PulseChat User").trim().slice(0, 80);
    const safeEmail = (params.email || "").trim().slice(0, 160);
    const safePhoto = (params.photoUrl || "").trim().slice(0, 600);

    const privateDoc: Record<string, unknown> = {
      userId: params.uid,
      accountId,
      displayName: safeName,
      language: params.language,
      themeMode: params.themeMode,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safeEmail) privateDoc.email = safeEmail;
    if (safePhoto) privateDoc.photoUrl = safePhoto;

    const publicDoc: Record<string, unknown> = {
      userId: params.uid,
      accountId,
      displayName: safeName,
      displayNameLower: safeName.toLowerCase(),
      online: true,
      lastSeen: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safePhoto) publicDoc.photoUrl = safePhoto;

    const idDoc: Record<string, unknown> = {
      accountId,
      userId: params.uid,
      displayName: safeName,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safePhoto) idDoc.photoUrl = safePhoto;

    currentOp = "write";
    currentPath = `users/${params.uid}`;
    const batch = writeBatch(database);
    batch.set(userRef, privateDoc);
    batch.set(profileRef, publicDoc);
    batch.set(doc(database, "accountIds", accountId), idDoc);
    await batch.commit();

    return {
      id: params.uid,
      userId: params.uid,
      accountId,
      displayName: safeName,
      email: safeEmail,
      photoUrl: safePhoto,
      language: params.language,
      themeMode: params.themeMode,
    };
  } catch (err) {
    logFirestoreError(err, currentOp, currentPath);
    throw err;
  }
}

export async function setPresence(uid: string, online: boolean): Promise<void> {
  if (!db) return;
  const path = `profiles/${uid}`;
  let currentOp: FirestoreOp = "get";
  try {
    const ref = doc(db, "profiles", uid);
    const snap = await getDoc(ref);
    if (snap.exists()) {
      currentOp = "update";
      await updateDoc(ref, {
        online,
        lastSeen: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
  } catch (err) {
    logFirestoreError(err, currentOp, path);
    throw err;
  }
}

export async function updateDisplayName(uid: string, accountId: string, name: string): Promise<void> {
  const path = `users/${uid}`;
  try {
    const database = requireDb();
    const clean = name.trim().slice(0, 80);
    if (!clean) return;
    const batch = writeBatch(database);
    batch.update(doc(database, "users", uid), {
      displayName: clean,
      updatedAt: serverTimestamp(),
    });
    batch.update(doc(database, "profiles", uid), {
      displayName: clean,
      displayNameLower: clean.toLowerCase(),
      updatedAt: serverTimestamp(),
    });
    if (ACCOUNT_ID_REGEX.test(accountId)) {
      batch.update(doc(database, "accountIds", accountId), {
        displayName: clean,
        updatedAt: serverTimestamp(),
      });
    }
    await batch.commit();
  } catch (err) {
    logFirestoreError(err, "update", path);
    throw err;
  }
}

export async function updateUserPreferences(
  uid: string,
  prefs: { language?: AppLanguageCode; themeMode?: ThemeMode }
): Promise<void> {
  if (!db) return;
  const path = `users/${uid}`;
  try {
    const upd: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (prefs.language) upd.language = prefs.language;
    if (prefs.themeMode) upd.themeMode = prefs.themeMode;
    await updateDoc(doc(db, "users", uid), upd);
  } catch (err) {
    logFirestoreError(err, "update", path);
    throw err;
  }
}

export function subscribeUserPrivate(uid: string, cb: (user: UserPrivate | null) => void): Unsubscribe {
  const path = `users/${uid}`;
  return onSnapshot(
    doc(requireDb(), "users", uid),
    (snap) => {
      cb(snap.exists() ? ({ id: snap.id, ...snap.data() } as UserPrivate) : null);
    },
    (err) => logFirestoreError(err, "get", path)
  );
}

export function subscribeFriendRequests(uid: string, cb: (items: FriendRequest[]) => void): Unsubscribe {
  const path = "friendRequests";
  const q = query(collection(requireDb(), path), where("participantUids", "array-contains", uid));
  return onSnapshot(
    q,
    (snap) => {
      cb(snap.docs.map((d) => ({ id: d.id, ...d.data() } as FriendRequest)));
    },
    (err) => logFirestoreError(err, "list", path)
  );
}

export function subscribeConversations(uid: string, cb: (items: Conversation[]) => void): Unsubscribe {
  const path = "conversations";
  const q = query(collection(requireDb(), path), where("memberUids", "array-contains", uid));
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs.map((d) => ({ id: d.id, ...d.data() } as Conversation));
      items.sort((a, b) => (b.lastMessageAt?.toMillis() || 0) - (a.lastMessageAt?.toMillis() || 0));
      cb(items);
    },
    (err) => logFirestoreError(err, "list", path)
  );
}

export function subscribeMessages(conversationId: string, uid: string, cb: (items: ChatMessage[]) => void): Unsubscribe {
  const path = `conversations/${conversationId}/messages`;
  const q = query(
    collection(requireDb(), "conversations", conversationId, "messages"),
    where("memberUids", "array-contains", uid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs.map((d) => ({ id: d.id, ...d.data() } as ChatMessage));
      items.sort((a, b) => (a.createdAt?.toMillis() || Number.MAX_SAFE_INTEGER) - (b.createdAt?.toMillis() || Number.MAX_SAFE_INTEGER));
      cb(items);
    },
    (err) => logFirestoreError(err, "list", path)
  );
}

export function subscribeCalls(uid: string, cb: (items: CallSession[]) => void): Unsubscribe {
  const path = "calls";
  const q = query(collection(requireDb(), path), where("participantUids", "array-contains", uid));
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs.map((d) => ({ id: d.id, ...d.data() } as CallSession));
      items.sort((a, b) => (b.updatedAt?.toMillis() || 0) - (a.updatedAt?.toMillis() || 0));
      cb(items);
    },
    (err) => logFirestoreError(err, "list", path)
  );
}

export function subscribePublicProfile(uid: string, cb: (p: PublicProfile | null) => void): Unsubscribe {
  const path = `profiles/${uid}`;
  return onSnapshot(
    doc(requireDb(), "profiles", uid),
    (snap) => {
      cb(snap.exists() ? ({ id: snap.id, ...snap.data() } as PublicProfile) : null);
    },
    (err) => logFirestoreError(err, "get", path)
  );
}

export async function searchUsers(rawQuery: string): Promise<PublicProfile[]> {
  let currentOp: FirestoreOp = "list";
  let currentPath = "profiles";
  try {
    const database = requireDb();
    const trimmed = rawQuery.trim();
    if (!trimmed) return [];
    const exactId = parseAccountId(trimmed);
    if (exactId && trimmed.toUpperCase() === exactId) {
      currentOp = "get";
      currentPath = `accountIds/${exactId}`;
      const idSnap = await getDoc(doc(database, "accountIds", exactId));
      if (!idSnap.exists()) return [];
      const entry = idSnap.data();
      if (!entry.userId) return [];
      currentPath = `profiles/${entry.userId}`;
      const profileSnap = await getDoc(doc(database, "profiles", entry.userId));
      if (profileSnap.exists()) {
        return [{ id: profileSnap.id, ...profileSnap.data() } as PublicProfile];
      }
      return [
        {
          id: entry.userId,
          userId: entry.userId,
          accountId: entry.accountId,
          displayName: entry.displayName,
          displayNameLower: (entry.displayName || "").toLowerCase(),
          photoUrl: entry.photoUrl,
          online: false,
        },
      ];
    }

    const lower = trimmed.toLowerCase();
    currentOp = "list";
    currentPath = "profiles";
    const q = query(
      collection(database, "profiles"),
      where("displayNameLower", ">=", lower),
      where("displayNameLower", "<=", lower + "\uf8ff"),
      limit(15)
    );
    const snap = await getDocs(q);
    return snap.docs.map((d) => ({ id: d.id, ...d.data() } as PublicProfile));
  } catch (err) {
    logFirestoreError(err, currentOp, currentPath);
    throw err;
  }
}

export async function sendFriendRequest(me: UserPrivate, target: PublicProfile): Promise<void> {
  let currentOp: FirestoreOp = "get";
  let currentPath = "friendRequests";
  try {
    const database = requireDb();
    const targetUid = target.userId.trim();
    if (!targetUid || targetUid === me.userId) {
      throw new Error("Cannot add yourself");
    }
    if (!ACCOUNT_ID_REGEX.test(me.accountId)) {
      throw new Error(`Invalid sender account ID: ${me.accountId}`);
    }
    if (!ACCOUNT_ID_REGEX.test(target.accountId)) {
      throw new Error(`Invalid target account ID: ${target.accountId}`);
    }
    const id = friendRequestId(me.userId, targetUid);
    currentPath = `friendRequests/${id}`;
    const ref = doc(database, "friendRequests", id);

    currentOp = "get";
    const existing = await getDoc(ref);
    if (existing.exists()) {
      const status = existing.data().status;
      if (status === "pending" || status === "accepted") return;
      currentOp = "delete";
      await deleteDoc(ref);
    }

    const fromName = (me.displayName || "").trim().slice(0, 80) || "PulseChat User";
    const toName = (target.displayName || "").trim().slice(0, 80) || "PulseChat User";
    const payload: Record<string, unknown> = {
      fromUid: me.userId,
      toUid: targetUid,
      fromAccountId: me.accountId,
      fromName,
      toAccountId: target.accountId,
      toName,
      participantUids: [me.userId, targetUid].sort(),
      status: "pending",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (me.photoUrl) payload.fromPhotoUrl = me.photoUrl.slice(0, 600);
    if (target.photoUrl) payload.toPhotoUrl = target.photoUrl.slice(0, 600);

    currentOp = "create";
    await setDoc(ref, payload);
  } catch (err) {
    logFirestoreError(err, currentOp, currentPath);
    throw err;
  }
}

export async function respondToFriendRequest(requestId: string, accept: boolean): Promise<void> {
  const path = `friendRequests/${requestId}`;
  try {
    if (!requestId.trim()) throw new Error("Invalid friend request ID");
    await updateDoc(doc(requireDb(), "friendRequests", requestId), {
      status: accept ? "accepted" : "rejected",
      updatedAt: serverTimestamp(),
    });
  } catch (err) {
    logFirestoreError(err, "update", path);
    throw err;
  }
}

export async function openOrCreateDirectConversation(me: UserPrivate, other: PublicProfile): Promise<string> {
  let currentOp: FirestoreOp = "get";
  let currentPath = "conversations";
  try {
    const database = requireDb();
    const otherUid = other.userId.trim();
    if (!otherUid || otherUid === me.userId) {
      throw new Error("Invalid conversation peer");
    }
    const convId = directConversationId(me.userId, otherUid);
    currentPath = `conversations/${convId}`;
    const ref = doc(database, "conversations", convId);
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      const myName = (me.displayName || "").trim().slice(0, 80) || "PulseChat User";
      const otherName = (other.displayName || "").trim().slice(0, 80) || "PulseChat User";
      currentOp = "create";
      await setDoc(ref, {
        type: "direct",
        memberUids: [me.userId, otherUid].sort(),
        adminUids: [me.userId, otherUid].sort(),
        memberNames: { [me.userId]: myName, [otherUid]: otherName },
        memberPhotos: { [me.userId]: me.photoUrl || "", [otherUid]: other.photoUrl || "" },
        memberAccountIds: { [me.userId]: me.accountId, [otherUid]: other.accountId },
        createdBy: me.userId,
        lastMessageText: "",
        lastMessageType: "text",
        lastMessageSenderId: me.userId,
        lastMessageSenderName: myName,
        lastMessageAt: serverTimestamp(),
        unreadCounts: { [me.userId]: 0, [otherUid]: 0 },
        typingUids: [],
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    return convId;
  } catch (err) {
    logFirestoreError(err, currentOp, currentPath);
    throw err;
  }
}

export async function createGroupConversation(me: UserPrivate, title: string, members: PublicProfile[]): Promise<string> {
  const database = requireDb();
  const convId = `grp_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;
  const allUids = Array.from(new Set([me.userId, ...members.map((m) => m.userId)])).slice(0, 50);
  const memberNames: Record<string, string> = { [me.userId]: me.displayName };
  const memberPhotos: Record<string, string> = { [me.userId]: me.photoUrl || "" };
  const memberAccountIds: Record<string, string> = { [me.userId]: me.accountId };
  const unreadCounts: Record<string, number> = { [me.userId]: 0 };
  for (const m of members) {
    memberNames[m.userId] = m.displayName;
    memberPhotos[m.userId] = m.photoUrl || "";
    memberAccountIds[m.userId] = m.accountId;
    unreadCounts[m.userId] = 0;
  }
  await setDoc(doc(database, "conversations", convId), {
    type: "group",
    title: title.trim().slice(0, 80),
    memberUids: allUids,
    adminUids: [me.userId],
    memberNames,
    memberPhotos,
    memberAccountIds,
    createdBy: me.userId,
    lastMessageText: "",
    lastMessageType: "system",
    lastMessageSenderId: me.userId,
    lastMessageSenderName: me.displayName,
    lastMessageAt: serverTimestamp(),
    unreadCounts,
    typingUids: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return convId;
}

export async function addGroupMembers(conv: Conversation, newMembers: PublicProfile[]): Promise<void> {
  const updatedUids = Array.from(new Set([...conv.memberUids, ...newMembers.map((m) => m.userId)])).slice(0, 50);
  const memberNames = { ...conv.memberNames };
  const memberPhotos = { ...(conv.memberPhotos || {}) };
  const memberAccountIds = { ...conv.memberAccountIds };
  const unreadCounts = { ...conv.unreadCounts };
  for (const m of newMembers) {
    memberNames[m.userId] = m.displayName;
    memberPhotos[m.userId] = m.photoUrl || "";
    memberAccountIds[m.userId] = m.accountId;
    if (!(m.userId in unreadCounts)) unreadCounts[m.userId] = 0;
  }
  await updateDoc(doc(requireDb(), "conversations", conv.id), {
    memberUids: updatedUids,
    memberNames,
    memberPhotos,
    memberAccountIds,
    unreadCounts,
    updatedAt: serverTimestamp(),
  });
}

export async function leaveGroup(conv: Conversation, uid: string): Promise<void> {
  const memberNames = { ...conv.memberNames };
  const memberPhotos = { ...(conv.memberPhotos || {}) };
  const memberAccountIds = { ...conv.memberAccountIds };
  const unreadCounts = { ...conv.unreadCounts };
  delete memberNames[uid];
  delete memberPhotos[uid];
  delete memberAccountIds[uid];
  delete unreadCounts[uid];
  await updateDoc(doc(requireDb(), "conversations", conv.id), {
    memberUids: conv.memberUids.filter((id) => id !== uid),
    adminUids: conv.adminUids.filter((id) => id !== uid),
    typingUids: conv.typingUids.filter((id) => id !== uid),
    memberNames,
    memberPhotos,
    memberAccountIds,
    unreadCounts,
    updatedAt: serverTimestamp(),
  });
}

export async function sendMessage(params: {
  conversation: Conversation;
  me: UserPrivate;
  type: ChatMessage["type"];
  text: string;
  mediaName?: string;
  mediaMimeType?: string;
  mediaSizeBytes?: number;
  mediaDataBase64?: string;
  replyTo?: ChatMessage | null;
}): Promise<void> {
  const database = requireDb();
  const msgRef = doc(collection(database, "conversations", params.conversation.id, "messages"));
  const payload: Record<string, unknown> = {
    conversationId: params.conversation.id,
    senderId: params.me.userId,
    senderName: params.me.displayName.slice(0, 80),
    senderAccountId: params.me.accountId,
    type: params.type,
    text: params.text.slice(0, 4000),
    deliveredToUids: [params.me.userId],
    readByUids: [params.me.userId],
    deletedForAll: false,
    deletedForUids: [],
    memberUids: params.conversation.memberUids,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (params.mediaName) payload.mediaName = params.mediaName.slice(0, 180);
  if (params.mediaMimeType) payload.mediaMimeType = params.mediaMimeType.slice(0, 100);
  if (typeof params.mediaSizeBytes === "number") payload.mediaSizeBytes = params.mediaSizeBytes;
  if (params.mediaDataBase64) payload.mediaDataBase64 = params.mediaDataBase64.slice(0, 500000);
  if (params.replyTo) {
    payload.replyToMessageId = params.replyTo.id.slice(0, 128);
    payload.replyToSenderName = params.replyTo.senderName.slice(0, 80);
    payload.replyToText = (params.replyTo.text || params.replyTo.mediaName || "").slice(0, 300);
  }

  const unreadCounts = { ...params.conversation.unreadCounts };
  for (const uid of params.conversation.memberUids) {
    unreadCounts[uid] = uid === params.me.userId ? 0 : (unreadCounts[uid] || 0) + 1;
  }

  const batch = writeBatch(database);
  batch.set(msgRef, payload);
  batch.update(doc(database, "conversations", params.conversation.id), {
    lastMessageText: params.text.slice(0, 500),
    lastMessageType: params.type,
    lastMessageSenderId: params.me.userId,
    lastMessageSenderName: params.me.displayName.slice(0, 80),
    lastMessageAt: serverTimestamp(),
    unreadCounts,
    typingUids: params.conversation.typingUids.filter((u) => u !== params.me.userId),
    updatedAt: serverTimestamp(),
  });
  await batch.commit();
}

export async function markConversationRead(conv: Conversation, uid: string, messages: ChatMessage[]): Promise<void> {
  const database = requireDb();
  const unreadMsgs = messages.filter((m) => m.senderId !== uid && !m.readByUids.includes(uid));
  const needsReset = (conv.unreadCounts[uid] || 0) > 0;
  if (!needsReset && unreadMsgs.length === 0) return;

  const batch = writeBatch(database);
  if (needsReset) {
    batch.update(doc(database, "conversations", conv.id), {
      unreadCounts: { ...conv.unreadCounts, [uid]: 0 },
      updatedAt: serverTimestamp(),
    });
  }
  unreadMsgs.slice(0, 20).forEach((m) => {
    batch.update(doc(database, "conversations", conv.id, "messages", m.id), {
      deliveredToUids: Array.from(new Set([...m.deliveredToUids, uid])),
      readByUids: Array.from(new Set([...m.readByUids, uid])),
      updatedAt: serverTimestamp(),
    });
  });
  await batch.commit();
}

export async function setTyping(conv: Conversation, uid: string, typing: boolean): Promise<void> {
  const has = conv.typingUids.includes(uid);
  if (has === typing) return;
  const typingUids = typing ? Array.from(new Set([...conv.typingUids, uid])) : conv.typingUids.filter((x) => x !== uid);
  await updateDoc(doc(requireDb(), "conversations", conv.id), {
    typingUids,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteMessageForMe(convId: string, msg: ChatMessage, uid: string): Promise<void> {
  await updateDoc(doc(requireDb(), "conversations", convId, "messages", msg.id), {
    deletedForUids: Array.from(new Set([...msg.deletedForUids, uid])),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteMessageForEveryone(convId: string, msg: ChatMessage): Promise<void> {
  await updateDoc(doc(requireDb(), "conversations", convId, "messages", msg.id), {
    deletedForAll: true,
    text: "",
    mediaDataBase64: "",
    mediaName: "",
    updatedAt: serverTimestamp(),
  });
}

export async function editMessage(
  conv: Conversation,
  msg: ChatMessage,
  newText: string,
  myUid: string
): Promise<void> {
  const clean = newText.trim().slice(0, 4000);
  if (!clean) return;
  const database = requireDb();
  const batch = writeBatch(database);
  batch.update(doc(database, "conversations", conv.id, "messages", msg.id), {
    text: clean,
    edited: true,
    editedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  if (conv.lastMessageSenderId === myUid && conv.lastMessageText === msg.text) {
    batch.update(doc(database, "conversations", conv.id), {
      lastMessageText: clean.slice(0, 500),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
}

export async function createCallSession(params: {
  conversationId: string;
  me: UserPrivate;
  callee: PublicProfile;
  type: "voice" | "video";
  offerSdp?: string;
}): Promise<string> {
  const callId = `call_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;
  const payload: Record<string, unknown> = {
    conversationId: params.conversationId,
    callerId: params.me.userId,
    callerName: params.me.displayName.slice(0, 80),
    callerAccountId: params.me.accountId,
    calleeId: params.callee.userId,
    calleeName: params.callee.displayName.slice(0, 80),
    calleeAccountId: params.callee.accountId,
    participantUids: [params.me.userId, params.callee.userId].sort(),
    type: params.type,
    status: "ringing",
    callerCandidates: [],
    calleeCandidates: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (params.me.photoUrl) payload.callerPhotoUrl = params.me.photoUrl.slice(0, 600);
  if (params.callee.photoUrl) payload.calleePhotoUrl = params.callee.photoUrl.slice(0, 600);
  if (params.offerSdp) payload.offerSdp = params.offerSdp.slice(0, 16000);
  await setDoc(doc(requireDb(), "calls", callId), payload);
  return callId;
}

export async function updateCallStatus(callId: string, status: CallSession["status"], answerSdp?: string): Promise<void> {
  const upd: Record<string, unknown> = { status, updatedAt: serverTimestamp() };
  if (answerSdp) upd.answerSdp = answerSdp.slice(0, 16000);
  if (status === "ended" || status === "declined") {
    upd.screenSharingUid = "";
    upd.screenSharingName = "";
  }
  await updateDoc(doc(requireDb(), "calls", callId), upd);
}

export async function updateCallOfferSdp(callId: string, offerSdp: string): Promise<void> {
  await updateDoc(doc(requireDb(), "calls", callId), {
    offerSdp: offerSdp.slice(0, 16000),
    updatedAt: serverTimestamp(),
  });
}

export async function updateCallScreenSharing(
  callId: string,
  sharingUid: string,
  sharingName: string
): Promise<void> {
  await updateDoc(doc(requireDb(), "calls", callId), {
    screenSharingUid: sharingUid.slice(0, 128),
    screenSharingName: sharingName.slice(0, 80),
    updatedAt: serverTimestamp(),
  });
}

export async function appendIceCandidate(callId: string, role: "caller" | "callee", candidate: RTCIceCandidateInit): Promise<void> {
  const field = role === "caller" ? "callerCandidates" : "calleeCandidates";
  await updateDoc(doc(requireDb(), "calls", callId), {
    [field]: arrayUnion(JSON.stringify(candidate)),
    updatedAt: serverTimestamp(),
  });
}

export function compressImageFile(file: File, maxDim = 640): Promise<{ base64: string; size: number } | null> {
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onerror = () => resolve(null);
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => resolve(null);
      img.onload = () => {
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(img.width * scale));
        canvas.height = Math.max(1, Math.round(img.height * scale));
        const ctx = canvas.getContext("2d");
        if (!ctx) return resolve(null);
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        const dataUrl = canvas.toDataURL("image/jpeg", 0.68);
        const base64 = dataUrl.split(",")[1] || "";
        const size = Math.round((base64.length * 3) / 4);
        if (base64.length > 460000) resolve(null);
        else resolve({ base64, size });
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  });
}
