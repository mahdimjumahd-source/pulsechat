const CALL_NOTIFICATION_TAG = "pulsechat-active-call";

let activeNotification: Notification | null = null;

export function isNotificationSupported(): boolean {
  return typeof window !== "undefined" && "Notification" in window;
}

export async function requestCallNotificationPermission(): Promise<NotificationPermission | "unsupported"> {
  if (!isNotificationSupported()) return "unsupported";
  if (Notification.permission === "granted" || Notification.permission === "denied") {
    return Notification.permission;
  }
  try {
    return await Notification.requestPermission();
  } catch {
    return "denied";
  }
}

export interface OngoingCallNotificationOptions {
  callerName: string;
  bodyText: string;
  returnLabel?: string;
}

export async function showOngoingCallNotification({
  callerName,
  bodyText,
  returnLabel,
}: OngoingCallNotificationOptions): Promise<void> {
  if (!isNotificationSupported() || Notification.permission !== "granted") return;

  const options: NotificationOptions & {
    renotify?: boolean;
    actions?: Array<{ action: string; title: string }>;
  } = {
    body: bodyText,
    tag: CALL_NOTIFICATION_TAG,
    requireInteraction: true,
    silent: true,
    renotify: false,
    icon: "/favicon.ico",
  };

  if (returnLabel) {
    options.actions = [{ action: "return", title: returnLabel }];
  }

  // Prefer ServiceWorker notification when available for better background persistence on mobile browsers
  try {
    if ("serviceWorker" in navigator) {
      const reg = await navigator.serviceWorker.getRegistration();
      if (reg && typeof reg.showNotification === "function") {
        await reg.showNotification(callerName || "PulseChat", options);
        return;
      }
    }
  } catch {
    // Fall back to standard Notification constructor
  }

  try {
    activeNotification?.close();
    const notif = new Notification(callerName || "PulseChat", {
      body: bodyText,
      tag: CALL_NOTIFICATION_TAG,
      requireInteraction: true,
      silent: true,
      icon: "/favicon.ico",
    });
    notif.onclick = () => {
      try {
        window.focus();
      } catch {}
      notif.close();
      if (activeNotification === notif) activeNotification = null;
    };
    activeNotification = notif;
  } catch {
    // Ignore notification restrictions in embedded WebViews
  }
}

export async function closeOngoingCallNotification(): Promise<void> {
  try {
    activeNotification?.close();
  } catch {}
  activeNotification = null;

  try {
    if ("serviceWorker" in navigator) {
      const reg = await navigator.serviceWorker.getRegistration();
      if (reg && typeof reg.getNotifications === "function") {
        const list = await reg.getNotifications({ tag: CALL_NOTIFICATION_TAG });
        list.forEach((n) => n.close());
      }
    }
  } catch {}
}
