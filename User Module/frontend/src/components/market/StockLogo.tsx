"use client";

import React, { useEffect, useMemo, useState } from "react";

interface StockLogoProps {
  symbol?: string;
  logoUrl?: string;
  shortName: string;
  logoColor?: string;
  sizeClass?: string;
  textClass?: string;
  roundedClass?: string;
  className?: string;
}

export function StockLogo({
  symbol,
  logoUrl,
  shortName,
  logoColor = "bg-emerald-600",
  sizeClass = "w-9 h-9",
  textClass = "text-xs",
  roundedClass = "rounded-xl",
  className = "",
}: StockLogoProps) {
  const sources = useMemo(() => {
    const list: string[] = [];
    const norm = (symbol || "").trim().toUpperCase();
    if (norm) {
      const encoded = encodeURIComponent(norm);
      list.push(`https://assets.parqet.com/logos/symbol/${encoded}`);
      list.push(`https://financialmodelingprep.com/image-stock/${encoded}.png`);
    }
    if (logoUrl && !list.includes(logoUrl)) {
      list.push(logoUrl);
    }
    return list;
  }, [symbol, logoUrl]);

  const [sourceIdx, setSourceIdx] = useState(0);

  useEffect(() => {
    setSourceIdx(0);
  }, [symbol, logoUrl]);

  const label = (shortName || "ST").trim().slice(0, 2).toUpperCase();
  const activeSrc = sources[sourceIdx];

  if (activeSrc) {
    return (
      <div
        className={`${sizeClass} ${roundedClass} flex items-center justify-center shrink-0 overflow-hidden bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800 shadow-xs ${className}`}
      >
        <img
          src={activeSrc}
          alt={shortName}
          loading="lazy"
          referrerPolicy="no-referrer"
          onError={() => setSourceIdx((prev) => prev + 1)}
          className="w-full h-full object-contain p-0.5"
        />
      </div>
    );
  }

  return (
    <div
      className={`${sizeClass} ${roundedClass} flex items-center justify-center font-black ${textClass} text-white shrink-0 shadow-xs ${logoColor} ${className}`}
    >
      {label}
    </div>
  );
}
