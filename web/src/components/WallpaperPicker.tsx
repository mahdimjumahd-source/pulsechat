import React, { useRef } from "react";
import { Check, ImagePlus, RefreshCw, Wallpaper, X } from "lucide-react";
import type { Strings } from "../i18n/translations";
import { compressImageFile } from "../services/chatService";

export interface WebWallpaperPreset {
  id: string;
  lightBg: string;
  darkBg: string;
}

export const WEB_WALLPAPER_PRESETS: WebWallpaperPreset[] = [
  {
    id: "preset:emerald_mist",
    lightBg: "radial-gradient(circle at 20% 20%, #d4f2ea 0%, #eaf7f3 50%, #f3fbf8 100%)",
    darkBg: "radial-gradient(circle at 20% 20%, #10322b 0%, #0b1b18 55%, #07120f 100%)",
  },
  {
    id: "preset:midnight_aurora",
    lightBg: "linear-gradient(135deg, #e5f0fb 0%, #e0f4f1 50%, #eceafd 100%)",
    darkBg: "linear-gradient(135deg, #0a1324 0%, #0d2829 50%, #17132b 100%)",
  },
  {
    id: "preset:warm_sand",
    lightBg: "linear-gradient(135deg, #fcf3e6 0%, #f6e7d4 50%, #faf6f0 100%)",
    darkBg: "linear-gradient(135deg, #1b1611 0%, #241d15 50%, #15120e 100%)",
  },
  {
    id: "preset:ocean_breeze",
    lightBg: "linear-gradient(135deg, #e2f4fa 0%, #d5eaf6 50%, #ecf6fb 100%)",
    darkBg: "linear-gradient(135deg, #091b24 0%, #0d2633 50%, #08151c 100%)",
  },
  {
    id: "preset:lavender_dusk",
    lightBg: "linear-gradient(135deg, #f3ecfc 0%, #e9e2f8 50%, #f9edf4 100%)",
    darkBg: "linear-gradient(135deg, #171124 0%, #211730 50%, #1d1322 100%)",
  },
];

export function wallpaperStyleFor(value: string, isDark: boolean): React.CSSProperties {
  if (value.startsWith("data:image/")) {
    return {
      backgroundImage: `linear-gradient(${
        isDark ? "rgba(0,0,0,0.45), rgba(0,0,0,0.45)" : "rgba(255,255,255,0.22), rgba(255,255,255,0.22)"
      }), url("${value}")`,
      backgroundSize: "cover",
      backgroundPosition: "center",
    };
  }
  const preset = WEB_WALLPAPER_PRESETS.find((p) => p.id === value);
  if (preset) {
    return {
      backgroundImage: isDark ? preset.darkBg : preset.lightBg,
    };
  }
  return {};
}

interface WallpaperPickerModalProps {
  t: Strings;
  current: string;
  isDark: boolean;
  onSelect: (value: string) => void;
  onNotify: (msg: string) => void;
  onClose: () => void;
}

export const WallpaperPickerModal: React.FC<WallpaperPickerModalProps> = ({
  t,
  current,
  isDark,
  onSelect,
  onNotify,
  onClose,
}) => {
  const inputRef = useRef<HTMLInputElement | null>(null);

  async function handleFile(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    const compressed = await compressImageFile(file, 1080);
    if (!compressed) {
      onNotify(t.fileTooLargeNotice);
      return;
    }
    const dataUrl = `data:image/jpeg;base64,${compressed.base64}`;
    onSelect(dataUrl);
    onNotify(t.wallpaperUpdated);
    onClose();
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4">
      <div className="w-full max-w-md overflow-hidden rounded-3xl bg-white dark:bg-[#12201C] shadow-2xl border border-slate-200/70 dark:border-slate-800">
        <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 px-5 py-4">
          <div className="flex items-center gap-2 font-bold">
            <Wallpaper className="h-5 w-5 text-[#096E5E] dark:text-[#43CFAF]" />
            <span>{t.chatWallpaperTitle}</span>
          </div>
          <button
            onClick={onClose}
            className="rounded-full p-1.5 hover:bg-slate-100 dark:hover:bg-[#1B2E29]"
            aria-label={t.close}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="p-5 space-y-4">
          <div className="grid grid-cols-3 gap-2.5">
            {[{ id: "none", label: t.wallpaperDefault }, ...WEB_WALLPAPER_PRESETS.map((p) => ({ id: p.id, label: "" }))].map(
              (item) => {
                const selected = current === item.id;
                const style = item.id === "none" ? undefined : wallpaperStyleFor(item.id, isDark);
                return (
                  <button
                    key={item.id}
                    onClick={() => {
                      onSelect(item.id);
                      onNotify(t.wallpaperUpdated);
                      onClose();
                    }}
                    style={style}
                    className={`relative h-20 rounded-2xl border transition overflow-hidden flex items-center justify-center ${
                      item.id === "none" ? "bg-[#F5F8F7] dark:bg-[#0B1412]" : ""
                    } ${
                      selected
                        ? "border-2 border-[#096E5E] dark:border-[#43CFAF] ring-2 ring-[#096E5E]/20"
                        : "border-slate-200 dark:border-slate-700 hover:scale-[1.02]"
                    }`}
                  >
                    {item.label && <span className="text-[11px] font-medium text-slate-500">{item.label}</span>}
                    {selected && (
                      <span className="absolute top-1.5 end-1.5 flex h-5 w-5 items-center justify-center rounded-full bg-[#096E5E] text-white">
                        <Check className="h-3 w-3" />
                      </span>
                    )}
                  </button>
                );
              }
            )}
          </div>

          <input ref={inputRef} type="file" accept="image/*" className="hidden" onChange={handleFile} />
          <button
            onClick={() => inputRef.current?.click()}
            className="flex w-full items-center justify-center gap-2 rounded-full bg-[#096E5E] hover:bg-[#075347] text-white py-3 text-sm font-semibold transition shadow-sm"
          >
            <ImagePlus className="h-4 w-4" />
            <span>{t.wallpaperPickPhoto}</span>
          </button>

          {current !== "none" && (
            <button
              onClick={() => {
                onSelect("none");
                onNotify(t.wallpaperUpdated);
                onClose();
              }}
              className="flex w-full items-center justify-center gap-2 rounded-full border border-slate-200 dark:border-slate-700 py-2.5 text-sm font-semibold hover:bg-slate-50 dark:hover:bg-[#1B2E29] transition"
            >
              <RefreshCw className="h-4 w-4" />
              <span>{t.wallpaperReset}</span>
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
