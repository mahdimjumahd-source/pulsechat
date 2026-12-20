import type { AppLanguageCode } from "../types";

export interface LanguageMeta {
  code: AppLanguageCode;
  nativeName: string;
  flag: string;
  dir: "rtl" | "ltr";
}

export const LANGUAGES: LanguageMeta[] = [
  { code: "ar", nativeName: "العربية", flag: "🇸🇦", dir: "rtl" },
  { code: "en", nativeName: "English", flag: "🇺🇸", dir: "ltr" },
  { code: "zh", nativeName: "中文", flag: "🇨🇳", dir: "ltr" },
  { code: "es", nativeName: "Español", flag: "🇪🇸", dir: "ltr" },
  { code: "ru", nativeName: "Русский", flag: "🇷🇺", dir: "ltr" },
  { code: "fr", nativeName: "Français", flag: "🇫🇷", dir: "ltr" },
  { code: "tr", nativeName: "Türkçe", flag: "🇹🇷", dir: "ltr" },
];

export interface Strings {
  appName: string;
  tagline: string;
  authSubtitle: string;
  continueWithGoogle: string;
  continueWithFacebook: string;
  emailPasswordOption: string;
  authRequiredNotice: string;
  providerUnavailableTitle: string;
  facebookUnavailableMessage: string;
  emailUnavailableMessage: string;
  missingConfigTitle: string;
  missingConfigBody: string;
  signingIn: string;
  signInFailed: string;
  ok: string;
  cancel: string;
  close: string;
  save: string;
  tabChats: string;
  tabFriends: string;
  tabGroups: string;
  tabProfile: string;
  searchChatsHint: string;
  searchInChatHint: string;
  newChat: string;
  newGroup: string;
  noChatsTitle: string;
  noChatsSubtitle: string;
  addFriendCta: string;
  scanQrCta: string;
  friendsEmptyTitle: string;
  friendsEmptySubtitle: string;
  searchFriendHint: string;
  searchButton: string;
  userNotFound: string;
  cannotAddSelf: string;
  requestSent: string;
  incomingRequests: string;
  outgoingRequests: string;
  pendingLabel: string;
  accept: string;
  decline: string;
  chatNow: string;
  myFriends: string;
  online: string;
  offline: string;
  scanQrTitle: string;
  scanQrHint: string;
  qrInvalid: string;
  cameraPermissionDenied: string;
  myQrTitle: string;
  accountIdLabel: string;
  copyInviteLink: string;
  inviteLinkCopied: string;
  shareQr: string;
  saveQr: string;
  languageLabel: string;
  themeLabel: string;
  themeSystem: string;
  themeLight: string;
  themeDark: string;
  signOut: string;
  profileTitle: string;
  editDisplayName: string;
  typeMessageHint: string;
  send: string;
  attachImage: string;
  attachFile: string;
  recordVoice: string;
  recordingVoice: string;
  typingNow: string;
  noMessagesYet: string;
  messageDeletedAll: string;
  deleteForMe: string;
  deleteForEveryone: string;
  reply: string;
  replyingTo: string;
  voiceMessageLabel: string;
  imageMessageLabel: string;
  fileMessageLabel: string;
  fileTooLargeNotice: string;
  groupNameHint: string;
  selectMembers: string;
  createGroup: string;
  groupsEmptyTitle: string;
  groupsEmptySubtitle: string;
  leaveGroup: string;
  addMembers: string;
  membersCount: (n: number) => string;
  voiceCall: string;
  videoCall: string;
  incomingVoiceCall: string;
  incomingVideoCall: string;
  calling: string;
  callConnected: string;
  callEnded: string;
  callDeclined: string;
  mute: string;
  unmute: string;
  cameraOn: string;
  cameraOff: string;
  switchCamera: string;
  endCall: string;
  selectChatPrompt: string;
  noFriendsToAdd: string;
  notificationsNote: string;
  emptySearchResults: string;
  aboutTitle: string;
  aboutDescription: string;
  madeByLabel: string;
  madeByShort: string;
  copyrightFull: string;
  footerCopyright: string;
  myYouTubeButton: string;
  developerTitle: string;
  developerName: string;
  developerBio: string;
  skipSplash: string;
  chatWallpaperTitle: string;
  wallpaperDefault: string;
  wallpaperPickPhoto: string;
  wallpaperUpdated: string;
  wallpaperReset: string;
  shareScreen: string;
  stopSharing: string;
  screenSharingActive: string;
  peerStartedScreenShare: (name: string) => string;
  peerStoppedScreenShare: (name: string) => string;
  screenShareDenied: string;
  screenShareUnsupported: string;
  screenShareLowQuality: string;
  screenShareHdLabel: string;
  screenShareChooseHint: string;
}

export const YOUTUBE_CHANNEL_URL = "https://www.youtube.com/@mhdy_m7006";

const ar: Strings = {
  appName: "PulseChat",
  tagline: "تواصل فوري، خاص، ومتعدد اللغات",
  authSubtitle: "سجّل الدخول بحسابك الحقيقي لبدء المحادثات والمكالمات. لا يوجد وضع ضيف أو حسابات تجريبية.",
  continueWithGoogle: "المتابعة باستخدام Google",
  continueWithFacebook: "المتابعة باستخدام Facebook",
  emailPasswordOption: "البريد الإلكتروني وكلمة المرور",
  authRequiredNotice: "يلزم تسجيل الدخول بحساب حقيقي لاستخدام التطبيق — بدون وضع ضيف.",
  providerUnavailableTitle: "يتطلب تفعيل إضافي",
  facebookUnavailableMessage: "تسجيل الدخول عبر Facebook يتطلب ربط Meta Developer وتفعيله في Firebase Console. يمكنك المتابعة الآن عبر Google Sign-In.",
  emailUnavailableMessage: "المصادقة بالبريد وكلمة المرور غير مفعّلة تلقائياً في هذه البيئة. يرجى تفعيلها في Firebase Console أو المتابعة عبر Google Sign-In.",
  missingConfigTitle: "إعداد Firebase للويب مطلوب",
  missingConfigBody: "انسخ ملف web/.env.example إلى web/.env وأضف VITE_FIREBASE_API_KEY و VITE_FIREBASE_APP_ID من لوحة Firebase Console (Project Settings → Web App).",
  signingIn: "جارٍ تسجيل الدخول...",
  signInFailed: "تعذّر تسجيل الدخول. يرجى المحاولة مجدداً.",
  ok: "حسناً",
  cancel: "إلغاء",
  close: "إغلاق",
  save: "حفظ",
  tabChats: "المحادثات",
  tabFriends: "الأصدقاء",
  tabGroups: "المجموعات",
  tabProfile: "حسابي",
  searchChatsHint: "ابحث عن محادثة أو صديق...",
  searchInChatHint: "ابحث داخل المحادثة...",
  newChat: "محادثة جديدة",
  newGroup: "مجموعة جديدة",
  noChatsTitle: "لا توجد محادثات بعد",
  noChatsSubtitle: "التطبيق يبدأ فارغاً تماماً. أضف صديقاً برقم التعريف (PX) أو امسح رمز QR لبدء الدردشة.",
  addFriendCta: "إضافة صديق",
  scanQrCta: "مسح QR",
  friendsEmptyTitle: "قائمة الأصدقاء فارغة",
  friendsEmptySubtitle: "ابحث عن مستخدمين حقيقيين باستخدام رقم التعريف مثل PX-482917 أو الاسم أو رمز QR.",
  searchFriendHint: "أدخل رقم ID (مثل PX-482917) أو الاسم",
  searchButton: "بحث",
  userNotFound: "لم يتم العثور على مستخدم مطابق.",
  cannotAddSelf: "لا يمكنك إضافة نفسك.",
  requestSent: "تم إرسال الطلب",
  incomingRequests: "طلبات الصداقة الواردة",
  outgoingRequests: "الطلبات المرسلة",
  pendingLabel: "قيد الانتظار",
  accept: "قبول",
  decline: "رفض",
  chatNow: "محادثة",
  myFriends: "أصدقائي",
  online: "متصل الآن",
  offline: "غير متصل",
  scanQrTitle: "مسح رمز QR",
  scanQrHint: "وجّه الكاميرا نحو رمز QR الخاص بحساب صديقك.",
  qrInvalid: "رمز QR غير صالح لحساب PulseChat.",
  cameraPermissionDenied: "تم رفض إذن الكاميرا. يرجى السماح بالكاميرا من إعدادات المتصفح.",
  myQrTitle: "رمز QR الخاص بي",
  accountIdLabel: "رقم التعريف",
  copyInviteLink: "نسخ رابط الدعوة",
  inviteLinkCopied: "تم نسخ رابط الدعوة",
  shareQr: "مشاركة الرمز",
  saveQr: "حفظ الرمز",
  languageLabel: "اللغة",
  themeLabel: "المظهر",
  themeSystem: "تلقائي",
  themeLight: "فاتح",
  themeDark: "داكن",
  signOut: "تسجيل الخروج",
  profileTitle: "الملف الشخصي",
  editDisplayName: "تعديل الاسم",
  typeMessageHint: "اكتب رسالة...",
  send: "إرسال",
  attachImage: "إرسال صورة",
  attachFile: "إرسال ملف",
  recordVoice: "رسالة صوتية",
  recordingVoice: "جارٍ التسجيل...",
  typingNow: "يكتب الآن...",
  noMessagesYet: "لا توجد رسائل بعد. ابدأ التحية!",
  messageDeletedAll: "تم حذف هذه الرسالة",
  deleteForMe: "حذف لنفسي",
  deleteForEveryone: "حذف للجميع",
  reply: "رد",
  replyingTo: "الرد على",
  voiceMessageLabel: "رسالة صوتية",
  imageMessageLabel: "صورة",
  fileMessageLabel: "ملف",
  fileTooLargeNotice: "الملف كبير جداً (الحد 340 كيلوبايت بدون تفعيل Firebase Storage).",
  groupNameHint: "اسم المجموعة",
  selectMembers: "اختر الأعضاء من أصدقائك",
  createGroup: "إنشاء المجموعة",
  groupsEmptyTitle: "لا توجد مجموعات بعد",
  groupsEmptySubtitle: "أنشئ مجموعة مع أصدقائك المضافين للتواصل الجماعي.",
  leaveGroup: "مغادرة المجموعة",
  addMembers: "إضافة أعضاء",
  membersCount: (n) => `${n} أعضاء`,
  voiceCall: "مكالمة صوتية",
  videoCall: "مكالمة فيديو",
  incomingVoiceCall: "مكالمة صوتية واردة",
  incomingVideoCall: "مكالمة فيديو واردة",
  calling: "جارٍ الاتصال...",
  callConnected: "متصل",
  callEnded: "انتهت المكالمة",
  callDeclined: "تم رفض المكالمة",
  mute: "كتم الصوت",
  unmute: "إلغاء الكتم",
  cameraOn: "تشغيل الكاميرا",
  cameraOff: "إيقاف الكاميرا",
  switchCamera: "تبديل الكاميرا",
  endCall: "إنهاء",
  selectChatPrompt: "اختر محادثة أو ابدأ محادثة جديدة مع أحد أصدقائك",
  noFriendsToAdd: "أضف أصدقاء أولاً لإنشاء مجموعة.",
  notificationsNote: "إشعارات الدفع في الخلفية تتطلب تفعيل FCM ومفتاح VAPID في Firebase Console.",
  emptySearchResults: "لا توجد نتائج مطابقة للبحث.",
  aboutTitle: "حول التطبيق",
  aboutDescription: "تطبيق مراسلة فوري عصري وآمن يدعم 7 لغات، والمحادثات الفردية والجماعية، ورمز QR، والمكالمات الصوتية والمرئية.",
  madeByLabel: "صنع بواسطة: Mahdi",
  madeByShort: "صنع بواسطة Mahdi",
  copyrightFull: "جميع الحقوق محفوظة © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — جميع الحقوق محفوظة",
  myYouTubeButton: "قناتي على YouTube",
  developerTitle: "المطور",
  developerName: "Mahdi",
  developerBio: "مطور تطبيقات ومساعدات ذكاء اصطناعي",
  skipSplash: "متابعة",
  chatWallpaperTitle: "خلفية الدردشة",
  wallpaperDefault: "الافتراضية",
  wallpaperPickPhoto: "اختيار صورة من المعرض",
  wallpaperUpdated: "تم تحديث خلفية الدردشة",
  wallpaperReset: "إعادة ضبط الخلفية",
  shareScreen: "مشاركة الشاشة",
  stopSharing: "إيقاف مشاركة الشاشة",
  screenSharingActive: "جارٍ مشاركة الشاشة",
  peerStartedScreenShare: (name) => `بدأ ${name} مشاركة الشاشة`,
  peerStoppedScreenShare: (name) => `أوقف ${name} مشاركة الشاشة`,
  screenShareDenied: "تم رفض إذن مشاركة الشاشة. يمكنك السماح به من نافذة المتصفح أو إعدادات الأذونات.",
  screenShareUnsupported: "متصفحك أو جهازك لا يدعم مشاركة الشاشة (getDisplayMedia).",
  screenShareLowQuality: "تم خفض الجودة تلقائياً بسبب ضعف الاتصال",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "يمكنك اختيار الشاشة كاملة أو نافذة تطبيق أو تبويب متصفح.",
};

const en: Strings = {
  appName: "PulseChat",
  tagline: "Instant, private, multilingual messaging",
  authSubtitle: "Sign in with your real account to chat and call. No guest mode or demo data.",
  continueWithGoogle: "Continue with Google",
  continueWithFacebook: "Continue with Facebook",
  emailPasswordOption: "Email & Password",
  authRequiredNotice: "A real account is required to use this app — no guest access.",
  providerUnavailableTitle: "Additional Setup Required",
  facebookUnavailableMessage: "Facebook sign-in requires configuring Meta Developer and enabling OAuth in Firebase Console. You can continue with Google Sign-In.",
  emailUnavailableMessage: "Email/Password authentication is not enabled automatically here. Enable it in Firebase Console or use Google Sign-In.",
  missingConfigTitle: "Web Firebase Config Required",
  missingConfigBody: "Copy web/.env.example to web/.env and fill in VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID from Firebase Console (Project Settings → Web App).",
  signingIn: "Signing in...",
  signInFailed: "Sign-in failed. Please try again.",
  ok: "OK",
  cancel: "Cancel",
  close: "Close",
  save: "Save",
  tabChats: "Chats",
  tabFriends: "Friends",
  tabGroups: "Groups",
  tabProfile: "Profile",
  searchChatsHint: "Search chats or friends...",
  searchInChatHint: "Search in conversation...",
  newChat: "New Chat",
  newGroup: "New Group",
  noChatsTitle: "No conversations yet",
  noChatsSubtitle: "This app starts completely empty. Add a friend by ID (PX) or scan their QR code to begin.",
  addFriendCta: "Add Friend",
  scanQrCta: "Scan QR",
  friendsEmptyTitle: "No friends yet",
  friendsEmptySubtitle: "Search real users by Account ID (e.g. PX-482917), name, or scan their QR code.",
  searchFriendHint: "Enter Account ID (e.g. PX-482917) or name",
  searchButton: "Search",
  userNotFound: "No matching user found.",
  cannotAddSelf: "You cannot add yourself.",
  requestSent: "Request Sent",
  incomingRequests: "Incoming Requests",
  outgoingRequests: "Sent Requests",
  pendingLabel: "Pending",
  accept: "Accept",
  decline: "Decline",
  chatNow: "Chat",
  myFriends: "My Friends",
  online: "Online",
  offline: "Offline",
  scanQrTitle: "Scan QR Code",
  scanQrHint: "Point your camera at a friend's PulseChat QR code.",
  qrInvalid: "Invalid PulseChat QR code.",
  cameraPermissionDenied: "Camera permission was denied. Please enable it in your browser settings.",
  myQrTitle: "My QR Code",
  accountIdLabel: "Account ID",
  copyInviteLink: "Copy Invite Link",
  inviteLinkCopied: "Invite link copied",
  shareQr: "Share QR",
  saveQr: "Save QR",
  languageLabel: "Language",
  themeLabel: "Appearance",
  themeSystem: "System",
  themeLight: "Light",
  themeDark: "Dark",
  signOut: "Sign Out",
  profileTitle: "Profile",
  editDisplayName: "Edit Name",
  typeMessageHint: "Type a message...",
  send: "Send",
  attachImage: "Send Image",
  attachFile: "Send File",
  recordVoice: "Voice Note",
  recordingVoice: "Recording...",
  typingNow: "typing...",
  noMessagesYet: "No messages yet. Say hello!",
  messageDeletedAll: "This message was deleted",
  deleteForMe: "Delete for me",
  deleteForEveryone: "Delete for everyone",
  reply: "Reply",
  replyingTo: "Replying to",
  voiceMessageLabel: "Voice message",
  imageMessageLabel: "Photo",
  fileMessageLabel: "File",
  fileTooLargeNotice: "File too large (340 KB limit without Firebase Storage).",
  groupNameHint: "Group name",
  selectMembers: "Select friends to add",
  createGroup: "Create Group",
  groupsEmptyTitle: "No groups yet",
  groupsEmptySubtitle: "Create a group with your added friends.",
  leaveGroup: "Leave Group",
  addMembers: "Add Members",
  membersCount: (n) => `${n} members`,
  voiceCall: "Voice Call",
  videoCall: "Video Call",
  incomingVoiceCall: "Incoming voice call",
  incomingVideoCall: "Incoming video call",
  calling: "Calling...",
  callConnected: "Connected",
  callEnded: "Call ended",
  callDeclined: "Call declined",
  mute: "Mute",
  unmute: "Unmute",
  cameraOn: "Camera On",
  cameraOff: "Camera Off",
  switchCamera: "Switch Camera",
  endCall: "End",
  selectChatPrompt: "Select a conversation or start a new chat with a friend",
  noFriendsToAdd: "Add friends first to create a group.",
  notificationsNote: "Background push notifications require FCM and a VAPID key in Firebase Console.",
  emptySearchResults: "No matching results found.",
  aboutTitle: "About App",
  aboutDescription: "A modern, private, multilingual messaging app supporting 7 languages, 1:1 & group chats, QR friend discovery, and voice/video calls.",
  madeByLabel: "Made by: Mahdi",
  madeByShort: "Made by Mahdi",
  copyrightFull: "All rights reserved © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — All rights reserved",
  myYouTubeButton: "My YouTube Channel",
  developerTitle: "Developer",
  developerName: "Mahdi",
  developerBio: "Apps & AI Assistants Developer",
  skipSplash: "Continue",
  chatWallpaperTitle: "Chat Wallpaper",
  wallpaperDefault: "Default",
  wallpaperPickPhoto: "Choose Photo from Gallery",
  wallpaperUpdated: "Chat wallpaper updated",
  wallpaperReset: "Reset Wallpaper",
  shareScreen: "Share Screen",
  stopSharing: "Stop Sharing",
  screenSharingActive: "Sharing screen",
  peerStartedScreenShare: (name) => `${name} started sharing screen`,
  peerStoppedScreenShare: (name) => `${name} stopped sharing screen`,
  screenShareDenied: "Screen sharing permission was denied. Please allow it from your browser prompt or settings.",
  screenShareUnsupported: "Your browser or device does not support screen sharing (getDisplayMedia).",
  screenShareLowQuality: "Auto-adjusted quality (weak connection)",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "Choose entire screen, application window, or browser tab.",
};

const zh: Strings = {
  ...en,
  tagline: "即时、私密、多语言聊天",
  authSubtitle: "请使用真实账号登录以开始聊天和通话。无访客模式，无演示数据。",
  continueWithGoogle: "使用 Google 继续",
  continueWithFacebook: "使用 Facebook 继续",
  emailPasswordOption: "邮箱和密码",
  authRequiredNotice: "使用此应用必须登录真实账号 — 不支持访客模式。",
  providerUnavailableTitle: "需要额外配置",
  signingIn: "正在登录...",
  signInFailed: "登录失败，请重试。",
  ok: "确定",
  cancel: "取消",
  close: "关闭",
  save: "保存",
  tabChats: "聊天",
  tabFriends: "好友",
  tabGroups: "群组",
  tabProfile: "我的",
  searchChatsHint: "搜索聊天或好友...",
  searchInChatHint: "在聊天中搜索...",
  newChat: "发起聊天",
  newGroup: "新建群组",
  noChatsTitle: "暂无会话",
  noChatsSubtitle: "应用初始完全为空。通过 ID (PX) 添加好友或扫描二维码开始聊天。",
  addFriendCta: "添加好友",
  scanQrCta: "扫一扫",
  friendsEmptyTitle: "好友列表为空",
  friendsEmptySubtitle: "通过账号 ID（如 PX-482917）、昵称或二维码搜索真实用户。",
  searchFriendHint: "输入账号 ID 或昵称",
  searchButton: "搜索",
  userNotFound: "未找到匹配的用户。",
  cannotAddSelf: "不能添加自己。",
  requestSent: "已发送请求",
  incomingRequests: "收到的好友请求",
  outgoingRequests: "已发送的请求",
  pendingLabel: "等待中",
  accept: "接受",
  decline: "拒绝",
  chatNow: "发消息",
  myFriends: "我的好友",
  online: "在线",
  offline: "离线",
  scanQrTitle: "扫描二维码",
  scanQrHint: "将摄像头对准好友的 PulseChat 二维码。",
  qrInvalid: "无效的二维码。",
  myQrTitle: "我的二维码",
  accountIdLabel: "账号 ID",
  copyInviteLink: "复制邀请链接",
  inviteLinkCopied: "链接已复制",
  shareQr: "分享二维码",
  saveQr: "保存二维码",
  languageLabel: "语言",
  themeLabel: "外观",
  themeSystem: "跟随系统",
  themeLight: "浅色",
  themeDark: "深色",
  signOut: "退出登录",
  profileTitle: "个人资料",
  editDisplayName: "修改昵称",
  typeMessageHint: "输入消息...",
  send: "发送",
  typingNow: "正在输入...",
  noMessagesYet: "还没有消息，打个招呼吧！",
  messageDeletedAll: "此消息已撤回",
  deleteForMe: "仅对自己删除",
  deleteForEveryone: "为所有人删除",
  reply: "回复",
  replyingTo: "回复",
  voiceMessageLabel: "语音消息",
  imageMessageLabel: "图片",
  fileMessageLabel: "文件",
  groupNameHint: "群组名称",
  selectMembers: "选择好友",
  createGroup: "创建群组",
  groupsEmptyTitle: "暂无群组",
  groupsEmptySubtitle: "与已添加的好友创建群聊。",
  leaveGroup: "退出群组",
  addMembers: "添加成员",
  membersCount: (n) => `${n} 位成员`,
  voiceCall: "语音通话",
  videoCall: "视频通话",
  incomingVoiceCall: "语音来电",
  incomingVideoCall: "视频来电",
  calling: "正在呼叫...",
  callConnected: "已接通",
  callEnded: "通话结束",
  callDeclined: "已拒绝",
  mute: "静音",
  unmute: "取消静音",
  cameraOn: "开启摄像头",
  cameraOff: "关闭摄像头",
  switchCamera: "切换",
  endCall: "挂断",
  selectChatPrompt: "选择一个会话或与好友开始新聊天",
  noFriendsToAdd: "请先添加好友后再创建群组。",
  emptySearchResults: "未找到匹配结果。",
  aboutTitle: "关于应用",
  aboutDescription: "现代、私密的多语言即时通讯应用，支持 7 种语言、私聊与群聊、二维码加好友以及音视频通话。",
  madeByLabel: "开发者：Mahdi",
  madeByShort: "由 Mahdi 制作",
  copyrightFull: "版权所有 © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — 保留所有权利",
  myYouTubeButton: "我的 YouTube 频道",
  developerTitle: "开发者",
  developerName: "Mahdi",
  developerBio: "应用与人工智能助手开发者",
  skipSplash: "继续",
  chatWallpaperTitle: "聊天背景",
  wallpaperDefault: "默认",
  wallpaperPickPhoto: "从相册选择图片",
  wallpaperUpdated: "聊天背景已更新",
  wallpaperReset: "重置背景",
  shareScreen: "共享屏幕",
  stopSharing: "停止共享",
  screenSharingActive: "正在共享屏幕",
  peerStartedScreenShare: (name) => `${name} 开始了屏幕共享`,
  peerStoppedScreenShare: (name) => `${name} 停止了屏幕共享`,
  screenShareDenied: "屏幕共享权限被拒绝，请在浏览器设置中允许。",
  screenShareUnsupported: "当前浏览器或设备不支持屏幕共享。",
  screenShareLowQuality: "网络较弱，已自动降低画质",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "可选择整个屏幕、应用窗口或浏览器标签页。",
};

const es: Strings = {
  ...en,
  tagline: "Mensajería instantánea, privada y multilingüe",
  authSubtitle: "Inicia sesión con tu cuenta real. Sin modo invitado ni datos falsos.",
  continueWithGoogle: "Continuar con Google",
  continueWithFacebook: "Continuar con Facebook",
  emailPasswordOption: "Correo y contraseña",
  authRequiredNotice: "Se requiere una cuenta real — sin acceso de invitado.",
  ok: "Aceptar",
  cancel: "Cancelar",
  close: "Cerrar",
  save: "Guardar",
  tabChats: "Chats",
  tabFriends: "Amigos",
  tabGroups: "Grupos",
  tabProfile: "Perfil",
  searchChatsHint: "Buscar chats o amigos...",
  newChat: "Nuevo chat",
  newGroup: "Nuevo grupo",
  noChatsTitle: "Aún no hay conversaciones",
  noChatsSubtitle: "La app empieza vacía. Agrega un amigo por ID (PX) o escanea su QR.",
  addFriendCta: "Agregar amigo",
  scanQrCta: "Escanear QR",
  friendsEmptyTitle: "Sin amigos aún",
  searchButton: "Buscar",
  accept: "Aceptar",
  decline: "Rechazar",
  chatNow: "Chatear",
  myFriends: "Mis amigos",
  online: "En línea",
  offline: "Desconectado",
  myQrTitle: "Mi código QR",
  languageLabel: "Idioma",
  themeLabel: "Apariencia",
  themeSystem: "Sistema",
  themeLight: "Claro",
  themeDark: "Oscuro",
  signOut: "Cerrar sesión",
  typeMessageHint: "Escribe un mensaje...",
  send: "Enviar",
  typingNow: "escribiendo...",
  membersCount: (n) => `${n} miembros`,
  voiceCall: "Llamada de voz",
  videoCall: "Videollamada",
  calling: "Llamando...",
  callConnected: "Conectado",
  endCall: "Finalizar",
  selectChatPrompt: "Selecciona una conversación o inicia un nuevo chat",
  aboutTitle: "Acerca de",
  aboutDescription: "Una aplicación de mensajería moderna, privada y multilingüe con 7 idiomas, chats individuales y grupales, códigos QR y llamadas.",
  madeByLabel: "Creado por: Mahdi",
  madeByShort: "Creado por Mahdi",
  copyrightFull: "Todos los derechos reservados © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — Todos los derechos reservados",
  myYouTubeButton: "Mi canal de YouTube",
  developerTitle: "Desarrollador",
  developerName: "Mahdi",
  developerBio: "Desarrollador de apps y asistentes de IA",
  skipSplash: "Continuar",
  chatWallpaperTitle: "Fondo del chat",
  wallpaperDefault: "Predeterminado",
  wallpaperPickPhoto: "Elegir foto de la galería",
  wallpaperUpdated: "Fondo del chat actualizado",
  wallpaperReset: "Restablecer fondo",
  shareScreen: "Compartir pantalla",
  stopSharing: "Dejar de compartir",
  screenSharingActive: "Compartiendo pantalla",
  peerStartedScreenShare: (name) => `${name} empezó a compartir pantalla`,
  peerStoppedScreenShare: (name) => `${name} dejó de compartir pantalla`,
  screenShareDenied: "Permiso de pantalla denegado. Habilítalo en los permisos de tu navegador.",
  screenShareUnsupported: "Tu navegador o dispositivo no admite compartir pantalla.",
  screenShareLowQuality: "Calidad ajustada automáticamente (conexión débil)",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "Elige pantalla completa, ventana o pestaña.",
};

const ru: Strings = {
  ...en,
  tagline: "Мгновенные, приватные и многоязычные чаты",
  authSubtitle: "Войдите через реальный аккаунт. Без гостевого режима и демо-данных.",
  continueWithGoogle: "Продолжить с Google",
  continueWithFacebook: "Продолжить с Facebook",
  emailPasswordOption: "Email и пароль",
  authRequiredNotice: "Требуется реальный аккаунт — гостевой режим отключён.",
  ok: "ОК",
  cancel: "Отмена",
  close: "Закрыть",
  save: "Сохранить",
  tabChats: "Чаты",
  tabFriends: "Друзья",
  tabGroups: "Группы",
  tabProfile: "Профиль",
  searchChatsHint: "Поиск чатов или друзей...",
  newChat: "Новый чат",
  newGroup: "Новая группа",
  noChatsTitle: "Пока нет чатов",
  noChatsSubtitle: "Приложение запускается пустым. Добавьте друга по ID (PX) или QR-коду.",
  addFriendCta: "Добавить друга",
  scanQrCta: "Сканировать QR",
  friendsEmptyTitle: "Список друзей пуст",
  searchButton: "Найти",
  accept: "Принять",
  decline: "Отклонить",
  chatNow: "Написать",
  myFriends: "Мои друзья",
  online: "В сети",
  offline: "Не в сети",
  myQrTitle: "Мой QR-код",
  languageLabel: "Язык",
  themeLabel: "Тема",
  themeSystem: "Системная",
  themeLight: "Светлая",
  themeDark: "Тёмная",
  signOut: "Выйти",
  typeMessageHint: "Введите сообщение...",
  send: "Отправить",
  typingNow: "печатает...",
  membersCount: (n) => `${n} уч.`,
  voiceCall: "Аудиозвонок",
  videoCall: "Видеозвонок",
  calling: "Вызов...",
  callConnected: "Соединено",
  endCall: "Завершить",
  selectChatPrompt: "Выберите чат или начните новый диалог",
  aboutTitle: "О приложении",
  aboutDescription: "Современный приватный мессенджер с поддержкой 7 языков, личных и групповых чатов, QR-кодов и аудио/видеозвонков.",
  madeByLabel: "Создано: Mahdi",
  madeByShort: "Создано Mahdi",
  copyrightFull: "Все права защищены © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — Все права защищены",
  myYouTubeButton: "Мой канал на YouTube",
  developerTitle: "Разработчик",
  developerName: "Mahdi",
  developerBio: "Разработчик приложений и ИИ-ассистентов",
  skipSplash: "Продолжить",
  chatWallpaperTitle: "Обои чата",
  wallpaperDefault: "По умолчанию",
  wallpaperPickPhoto: "Выбрать фото из галереи",
  wallpaperUpdated: "Обои чата обновлены",
  wallpaperReset: "Сбросить обои",
  shareScreen: "Поделиться экраном",
  stopSharing: "Остановить показ",
  screenSharingActive: "Идёт показ экрана",
  peerStartedScreenShare: (name) => `${name} начал(а) показ экрана`,
  peerStoppedScreenShare: (name) => `${name} остановил(а) показ экрана`,
  screenShareDenied: "Доступ к показу экрана отклонён. Разрешите его в настройках браузера.",
  screenShareUnsupported: "Ваш браузер или устройство не поддерживает показ экрана.",
  screenShareLowQuality: "Качество снижено автоматически (слабое соединение)",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "Выберите весь экран, окно приложения или вкладку.",
};

const fr: Strings = {
  ...en,
  tagline: "Messagerie instantanée, privée et multilingue",
  authSubtitle: "Connectez-vous avec votre vrai compte. Aucun mode invité ni fausse donnée.",
  continueWithGoogle: "Continuer avec Google",
  continueWithFacebook: "Continuer avec Facebook",
  emailPasswordOption: "E-mail et mot de passe",
  authRequiredNotice: "Un vrai compte est requis — sans accès invité.",
  ok: "OK",
  cancel: "Annuler",
  close: "Fermer",
  save: "Enregistrer",
  tabChats: "Discussions",
  tabFriends: "Amis",
  tabGroups: "Groupes",
  tabProfile: "Profil",
  searchChatsHint: "Rechercher une discussion...",
  newChat: "Nouvelle discussion",
  newGroup: "Nouveau groupe",
  noChatsTitle: "Aucune discussion",
  noChatsSubtitle: "L'application démarre vide. Ajoutez un ami par ID (PX) ou QR code.",
  addFriendCta: "Ajouter un ami",
  scanQrCta: "Scanner QR",
  friendsEmptyTitle: "Aucun ami",
  searchButton: "Rechercher",
  accept: "Accepter",
  decline: "Refuser",
  chatNow: "Discuter",
  myFriends: "Mes amis",
  online: "En ligne",
  offline: "Hors ligne",
  myQrTitle: "Mon QR code",
  languageLabel: "Langue",
  themeLabel: "Apparence",
  themeSystem: "Système",
  themeLight: "Clair",
  themeDark: "Sombre",
  signOut: "Déconnexion",
  typeMessageHint: "Écrire un message...",
  send: "Envoyer",
  typingNow: "écrit...",
  membersCount: (n) => `${n} membres`,
  voiceCall: "Appel vocal",
  videoCall: "Appel vidéo",
  calling: "Appel...",
  callConnected: "Connecté",
  endCall: "Raccrocher",
  selectChatPrompt: "Sélectionnez une discussion ou démarrez un nouveau chat",
  aboutTitle: "À propos",
  aboutDescription: "Une messagerie moderne, privée et multilingue prenant en charge 7 langues, discussions privées et de groupe, QR codes et appels.",
  madeByLabel: "Créé par : Mahdi",
  madeByShort: "Créé par Mahdi",
  copyrightFull: "Tous droits réservés © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — Tous droits réservés",
  myYouTubeButton: "Ma chaîne YouTube",
  developerTitle: "Développeur",
  developerName: "Mahdi",
  developerBio: "Développeur d'applications et d'assistants IA",
  skipSplash: "Continuer",
  chatWallpaperTitle: "Fond du chat",
  wallpaperDefault: "Par défaut",
  wallpaperPickPhoto: "Choisir une photo",
  wallpaperUpdated: "Fond du chat mis à jour",
  wallpaperReset: "Réinitialiser",
  shareScreen: "Partager l'écran",
  stopSharing: "Arrêter le partage",
  screenSharingActive: "Partage d'écran actif",
  peerStartedScreenShare: (name) => `${name} partage son écran`,
  peerStoppedScreenShare: (name) => `${name} a arrêté le partage d'écran`,
  screenShareDenied: "Autorisation refusée. Activez le partage d'écran dans les paramètres du navigateur.",
  screenShareUnsupported: "Votre navigateur ne prend pas en charge le partage d'écran.",
  screenShareLowQuality: "Qualité réduite automatiquement (connexion faible)",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "Choisissez tout l'écran, une fenêtre ou un onglet.",
};

const tr: Strings = {
  ...en,
  tagline: "Anlık, gizli ve çok dilli mesajlaşma",
  authSubtitle: "Gerçek hesabınızla giriş yapın. Misafir modu veya sahte veri yoktur.",
  continueWithGoogle: "Google ile devam et",
  continueWithFacebook: "Facebook ile devam et",
  emailPasswordOption: "E-posta ve Şifre",
  authRequiredNotice: "Gerçek bir hesap gereklidir — misafir erişimi yoktur.",
  ok: "Tamam",
  cancel: "İptal",
  close: "Kapat",
  save: "Kaydet",
  tabChats: "Sohbetler",
  tabFriends: "Arkadaşlar",
  tabGroups: "Gruplar",
  tabProfile: "Profil",
  searchChatsHint: "Sohbet veya arkadaş ara...",
  newChat: "Yeni sohbet",
  newGroup: "Yeni grup",
  noChatsTitle: "Henüz sohbet yok",
  noChatsSubtitle: "Uygulama boş başlar. ID (PX) ile arkadaş ekleyin veya QR tarayın.",
  addFriendCta: "Arkadaş ekle",
  scanQrCta: "QR Tara",
  friendsEmptyTitle: "Arkadaş yok",
  searchButton: "Ara",
  accept: "Kabul et",
  decline: "Reddet",
  chatNow: "Sohbet",
  myFriends: "Arkadaşlarım",
  online: "Çevrimiçi",
  offline: "Çevrimdışı",
  myQrTitle: "QR Kodum",
  languageLabel: "Dil",
  themeLabel: "Görünüm",
  themeSystem: "Sistem",
  themeLight: "Açık",
  themeDark: "Koyu",
  signOut: "Çıkış yap",
  typeMessageHint: "Mesaj yazın...",
  send: "Gönder",
  typingNow: "yazıyor...",
  membersCount: (n) => `${n} üye`,
  voiceCall: "Sesli arama",
  videoCall: "Görüntülü arama",
  calling: "Aranıyor...",
  callConnected: "Bağlandı",
  endCall: "Bitir",
  selectChatPrompt: "Bir sohbet seçin veya yeni sohbet başlatın",
  aboutTitle: "Uygulama Hakkında",
  aboutDescription: "7 dili, birebir ve grup sohbetlerini, QR kod eklemeyi ve sesli/görüntülü aramaları destekleyen modern ve gizli mesajlaşma uygulaması.",
  madeByLabel: "Geliştiren: Mahdi",
  madeByShort: "Mahdi tarafından yapıldı",
  copyrightFull: "Tüm hakları saklıdır © 2026 Mahdi",
  footerCopyright: "© 2026 PulseChat — Tüm hakları saklıdır",
  myYouTubeButton: "YouTube Kanalım",
  developerTitle: "Geliştirici",
  developerName: "Mahdi",
  developerBio: "Uygulama ve Yapay Zeka Asistanları Geliştiricisi",
  skipSplash: "Devam et",
  chatWallpaperTitle: "Sohbet Duvar Kağıdı",
  wallpaperDefault: "Varsayılan",
  wallpaperPickPhoto: "Galeriden Fotoğraf Seç",
  wallpaperUpdated: "Sohbet duvar kağıdı güncellendi",
  wallpaperReset: "Sıfırla",
  shareScreen: "Ekran Paylaş",
  stopSharing: "Paylaşımı Durdur",
  screenSharingActive: "Ekran paylaşılıyor",
  peerStartedScreenShare: (name) => `${name} ekran paylaşmaya başladı`,
  peerStoppedScreenShare: (name) => `${name} ekran paylaşımını durdurdu`,
  screenShareDenied: "Ekran paylaşımı izni reddedildi. Tarayıcı ayarlarından izin verin.",
  screenShareUnsupported: "Tarayıcınız veya cihazınız ekran paylaşımını desteklemiyor.",
  screenShareLowQuality: "Kalite otomatik düşürüldü (zayıf bağlantı)",
  screenShareHdLabel: "HD 720p",
  screenShareChooseHint: "Tüm ekranı, uygulama penceresini veya sekme seçin.",
};

export const TRANSLATIONS: Record<AppLanguageCode, Strings> = {
  ar,
  en,
  zh,
  es,
  ru,
  fr,
  tr,
};
