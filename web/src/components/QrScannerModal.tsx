import React, { useEffect, useRef, useState } from "react";
import jsQR from "jsqr";
import { X, Camera } from "lucide-react";
import { parseAccountId } from "../services/chatService";
import type { Strings } from "../i18n/translations";

interface QrScannerModalProps {
  t: Strings;
  onScanned: (accountId: string) => void;
  onClose: () => void;
}

export const QrScannerModal: React.FC<QrScannerModalProps> = ({ t, onScanned, onClose }) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let stream: MediaStream | null = null;
    let rafId = 0;
    let cancelled = false;

    async function start() {
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: "environment" },
          audio: false,
        });
        if (cancelled) {
          stream.getTracks().forEach((tr) => tr.stop());
          return;
        }
        const video = videoRef.current;
        if (!video) return;
        video.srcObject = stream;
        await video.play();

        const scan = () => {
          if (cancelled || !videoRef.current || !canvasRef.current) return;
          const v = videoRef.current;
          const c = canvasRef.current;
          if (v.readyState === v.HAVE_ENOUGH_DATA) {
            c.width = v.videoWidth;
            c.height = v.videoHeight;
            const ctx = c.getContext("2d");
            if (ctx) {
              ctx.drawImage(v, 0, 0, c.width, c.height);
              const img = ctx.getImageData(0, 0, c.width, c.height);
              const code = jsQR(img.data, img.width, img.height, { inversionAttempts: "dontInvert" });
              if (code?.data) {
                const id = parseAccountId(code.data);
                if (id) {
                  cancelled = true;
                  onScanned(id);
                  return;
                } else {
                  setError(t.qrInvalid);
                }
              }
            }
          }
          rafId = requestAnimationFrame(scan);
        };
        rafId = requestAnimationFrame(scan);
      } catch {
        setError(t.cameraPermissionDenied);
      }
    }

    start();
    return () => {
      cancelled = true;
      if (rafId) cancelAnimationFrame(rafId);
      if (stream) stream.getTracks().forEach((tr) => tr.stop());
    };
  }, [onScanned, t.cameraPermissionDenied, t.qrInvalid]);

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4">
      <div className="w-full max-w-md overflow-hidden rounded-3xl bg-[#0D1E1A] text-white shadow-2xl">
        <div className="flex items-center justify-between px-5 py-4 border-b border-white/10">
          <div className="flex items-center gap-2 font-semibold">
            <Camera className="h-5 w-5 text-[#43CFAF]" />
            <span>{t.scanQrTitle}</span>
          </div>
          <button onClick={onClose} className="rounded-xl p-2 hover:bg-white/10" aria-label={t.close}>
            <X className="h-5 w-5" />
          </button>
        </div>
        <div className="relative aspect-square bg-black flex items-center justify-center">
          <video ref={videoRef} playsInline muted className="h-full w-full object-cover" />
          <canvas ref={canvasRef} className="hidden" />
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <div className="h-56 w-56 rounded-3xl border-2 border-[#43CFAF] shadow-[0_0_0_999px_rgba(0,0,0,0.4)]" />
          </div>
        </div>
        <div className="p-4 text-center text-sm text-emerald-100/90">
          {error ? <span className="text-red-300">{error}</span> : t.scanQrHint}
        </div>
      </div>
    </div>
  );
};
