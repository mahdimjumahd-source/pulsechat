import { useEffect } from "react";

/**
 * Syncs the live visual viewport height (above the mobile/WebView soft keyboard)
 * directly to CSS variables inside requestAnimationFrame to avoid React re-renders.
 */
export function useVisualViewport() {
  useEffect(() => {
    if (typeof window === "undefined") return;
    const root = document.documentElement;
    let rafId = 0;
    let maxHeight = window.visualViewport ? window.visualViewport.height : window.innerHeight;
    let lastOrientation = window.innerWidth > window.innerHeight ? "l" : "p";

    const isEditableFocused = () => {
      const el = document.activeElement;
      if (!el) return false;
      const tag = el.tagName;
      return tag === "INPUT" || tag === "TEXTAREA" || (el as HTMLElement).isContentEditable;
    };

    const applyViewport = () => {
      rafId = 0;
      const vv = window.visualViewport;
      const height = vv ? Math.round(vv.height) : window.innerHeight;
      const offsetTop = vv ? Math.max(0, Math.round(vv.offsetTop)) : 0;
      const orient = window.innerWidth > window.innerHeight ? "l" : "p";
      if (orient !== lastOrientation) {
        lastOrientation = orient;
        maxHeight = height;
      } else if (height > maxHeight) {
        maxHeight = height;
      }

      root.style.setProperty("--app-height", `${height}px`);
      root.style.setProperty("--app-offset-top", `${offsetTop}px`);

      const kbdOpen = isEditableFocused() && maxHeight - height > 120;
      if (kbdOpen) {
        root.dataset.kbdOpen = "true";
      } else {
        delete root.dataset.kbdOpen;
      }

      // Prevent outer document drift inside Android WebView / iOS Safari
      if (offsetTop > 0 || window.scrollY > 0) {
        window.scrollTo(0, 0);
      }
    };

    const scheduleApply = () => {
      if (rafId) return;
      rafId = window.requestAnimationFrame(applyViewport);
    };

    applyViewport();

    const vv = window.visualViewport;
    if (vv) {
      vv.addEventListener("resize", scheduleApply);
      vv.addEventListener("scroll", scheduleApply);
    }
    window.addEventListener("resize", scheduleApply);
    window.addEventListener("orientationchange", scheduleApply);
    document.addEventListener("focusin", scheduleApply);
    document.addEventListener("focusout", scheduleApply);

    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
      if (vv) {
        vv.removeEventListener("resize", scheduleApply);
        vv.removeEventListener("scroll", scheduleApply);
      }
      window.removeEventListener("resize", scheduleApply);
      window.removeEventListener("orientationchange", scheduleApply);
      document.removeEventListener("focusin", scheduleApply);
      document.removeEventListener("focusout", scheduleApply);
      delete root.dataset.kbdOpen;
    };
  }, []);
}

/**
 * Defers scrolling a message container to its bottom via requestAnimationFrame.
 * Avoids forcing synchronous layout recalculations during typing or keyboard open.
 */
export function scheduleScrollToBottom(
  container: HTMLElement | null,
  behavior: ScrollBehavior = "auto"
): number {
  if (!container) return 0;
  return window.requestAnimationFrame(() => {
    container.scrollTo({
      top: container.scrollHeight,
      behavior,
    });
  });
}
