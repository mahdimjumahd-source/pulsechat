import React from "react";

interface AvatarProps {
  name: string;
  photoUrl?: string;
  size?: number;
  online?: boolean;
  isGroup?: boolean;
}

export const Avatar: React.FC<AvatarProps> = ({
  name,
  photoUrl,
  size = 44,
  online,
  isGroup,
}) => {
  const initial = (name || "?").trim().charAt(0).toUpperCase();
  const dotSize = Math.max(10, Math.round(size * 0.26));

  return (
    <div className="relative shrink-0" style={{ width: size, height: size }}>
      {photoUrl ? (
        <img
          src={photoUrl}
          alt={name}
          className="h-full w-full rounded-full object-cover border border-slate-200 dark:border-slate-700"
        />
      ) : (
        <div
          className={`flex h-full w-full items-center justify-center rounded-full font-bold text-white ${
            isGroup
              ? "bg-gradient-to-br from-teal-600 to-emerald-800"
              : "bg-gradient-to-br from-emerald-700 to-slate-600"
          }`}
          style={{ fontSize: Math.max(13, Math.round(size * 0.38)) }}
        >
          {initial}
        </div>
      )}
      {typeof online === "boolean" && (
        <span
          className={`absolute bottom-0 end-0 rounded-full border-2 border-white dark:border-[#12201C] ${
            online ? "bg-[#18B86A]" : "bg-slate-400"
          }`}
          style={{ width: dotSize, height: dotSize }}
        />
      )}
    </div>
  );
};
