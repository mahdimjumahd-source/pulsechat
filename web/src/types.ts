import type { Timestamp } from "firebase/firestore";

export type AppLanguageCode = "ar" | "en" | "zh" | "es" | "ru" | "fr" | "tr";
export type ThemeMode = "system" | "light" | "dark";

export interface UserPrivate {
  id: string;
  userId: string;
  accountId: string;
  displayName: string;
  email?: string;
  photoUrl?: string;
  language?: AppLanguageCode;
  themeMode?: ThemeMode;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface PublicProfile {
  id: string;
  userId: string;
  accountId: string;
  displayName: string;
  displayNameLower: string;
  photoUrl?: string;
  online: boolean;
  lastSeen?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface FriendRequest {
  id: string;
  fromUid: string;
  toUid: string;
  fromAccountId: string;
  fromName: string;
  fromPhotoUrl?: string;
  toAccountId: string;
  toName: string;
  toPhotoUrl?: string;
  participantUids: string[];
  status: "pending" | "accepted" | "rejected";
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Conversation {
  id: string;
  type: "direct" | "group";
  title?: string;
  photoUrl?: string;
  memberUids: string[];
  adminUids: string[];
  memberNames: Record<string, string>;
  memberPhotos?: Record<string, string>;
  memberAccountIds: Record<string, string>;
  createdBy: string;
  lastMessageText: string;
  lastMessageType: string;
  lastMessageSenderId: string;
  lastMessageSenderName: string;
  lastMessageAt?: Timestamp | null;
  unreadCounts: Record<string, number>;
  typingUids: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ChatMessage {
  id: string;
  conversationId: string;
  senderId: string;
  senderName: string;
  senderAccountId: string;
  type: "text" | "image" | "file" | "voice" | "system";
  text: string;
  mediaName?: string;
  mediaMimeType?: string;
  mediaSizeBytes?: number;
  mediaDataBase64?: string;
  replyToMessageId?: string;
  replyToSenderName?: string;
  replyToText?: string;
  deliveredToUids: string[];
  readByUids: string[];
  deletedForAll: boolean;
  edited?: boolean;
  editedAt?: Timestamp | null;
  deletedForUids: string[];
  memberUids: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface CallSession {
  id: string;
  conversationId: string;
  callerId: string;
  callerName: string;
  callerAccountId: string;
  callerPhotoUrl?: string;
  calleeId: string;
  calleeName: string;
  calleeAccountId: string;
  calleePhotoUrl?: string;
  participantUids: string[];
  type: "voice" | "video";
  status: "ringing" | "accepted" | "declined" | "ended" | "missed";
  offerSdp?: string;
  answerSdp?: string;
  screenSharingUid?: string;
  screenSharingName?: string;
  callerCandidates: string[];
  calleeCandidates: string[];
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}
