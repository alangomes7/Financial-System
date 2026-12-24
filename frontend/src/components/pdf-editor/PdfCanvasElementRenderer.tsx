"use client";

import React from "react";
import { Image as ImageIcon } from "lucide-react";
import type { CompanyResponse, PdfCanvasElement } from "@/types/api";
import { resolvePreviewTokens } from "./canvas-engine";

interface PdfCanvasElementRendererProps {
  element: PdfCanvasElement;
  scale: number;
  mode: "edit" | "preview";
  company: CompanyResponse | null;
  logoUrl: string | null;
  assetUrls: Record<string, string>;
  pageNumber?: number;
  pageTotal?: number;
  isEditingText?: boolean;
  onTextChange?: (text: string) => void;
  onTextBlur?: () => void;
}

function renderTokenHighlightedText(raw: string): React.ReactNode {
  const parts = raw.split(/(\{\{\s*[a-zA-Z0-9_.]+\s*}})/g);
  return parts.map((part, idx) => {
    if (/^\{\{\s*[a-zA-Z0-9_.]+\s*}}$/.test(part)) {
      return (
        <span
          key={idx}
          className="inline-block rounded bg-indigo-500/20 px-1 py-0 font-mono text-[0.82em] font-semibold text-inherit ring-1 ring-inset ring-indigo-400/50"
        >
          {part}
        </span>
      );
    }
    return <React.Fragment key={idx}>{part}</React.Fragment>;
  });
}

function cssFontFamily(family?: string | null): string {
  switch (family) {
    case "TIMES_ROMAN":
      return "Georgia, 'Times New Roman', Times, serif";
    case "COURIER":
      return "'Courier New', Courier, monospace";
    default:
      return "Helvetica, Arial, sans-serif";
  }
}

function cssBorderStyle(style?: string | null): "solid" | "dashed" | "dotted" {
  if (style === "DASHED") return "dashed";
  if (style === "DOTTED") return "dotted";
  return "solid";
}

function hexToRgba(hex: string, opacity: number): string {
  const clean = hex.replace("#", "");
  if (clean.length !== 6) return `rgba(15, 23, 42, ${opacity})`;
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${opacity})`;
}

export function PdfCanvasElementRenderer({
  element: el,
  scale,
  mode,
  company,
  logoUrl,
  assetUrls,
  pageNumber = 1,
  pageTotal = 2,
  isEditingText = false,
  onTextChange,
  onTextBlur,
}: PdfCanvasElementRendererProps) {
  if (el.visible === false) return null;

  const w = el.width * scale;
  const h = el.height * scale;
  const opacity = el.opacity ?? 1;
  const borderWidth = (el.borderWidth ?? 0) * scale;
  const radius = (el.borderRadius ?? 0) * scale;

  const shadowCss =
    el.shadowEnabled && el.type !== "LINE"
      ? `${(el.shadowOffsetX ?? 1) * scale}px ${(el.shadowOffsetY ?? 2) * scale}px ${(el.shadowBlur ?? 4) * scale}px ${hexToRgba(el.shadowColor || "#0F172A", el.shadowOpacity ?? 0.2)}`
      : undefined;

  const boxStyle: React.CSSProperties = {
    width: "100%",
    height: "100%",
    opacity,
    backgroundColor: el.backgroundColor || "transparent",
    border:
      borderWidth > 0 && el.type !== "LINE"
        ? `${borderWidth}px ${cssBorderStyle(el.borderStyle)} ${el.borderColor || "#CBD5E1"}`
        : undefined,
    borderRadius: el.type === "CIRCLE" ? "50%" : radius > 0 ? `${radius}px` : undefined,
    boxShadow: shadowCss,
    boxSizing: "border-box",
    overflow: "hidden",
    position: "relative",
  };

  if (el.type === "RECTANGLE" || el.type === "CIRCLE") {
    return <div style={boxStyle} />;
  }

  if (el.type === "LINE") {
    const sw = Math.max(0.5, (el.strokeWidth ?? 1.5) * scale);
    const color = el.strokeColor || "#CBD5E1";
    const dashArray =
      el.strokeStyle === "DASHED"
        ? `${Math.max(2, sw * 4)} ${Math.max(2, sw * 2.5)}`
        : el.strokeStyle === "DOTTED"
          ? `${Math.max(1, sw)} ${Math.max(1.5, sw * 2)}`
          : undefined;
    const dir = el.lineDirection || "HORIZONTAL";
    const x1 = dir === "VERTICAL" ? w / 2 : 0;
    const y1 = dir === "HORIZONTAL" ? h / 2 : 0;
    const x2 = dir === "VERTICAL" ? w / 2 : w;
    const y2 = dir === "HORIZONTAL" ? h / 2 : h;
    return (
      <svg width={w} height={h} style={{ opacity, overflow: "visible", display: "block" }}>
        <line
          x1={x1}
          y1={y1}
          x2={x2}
          y2={y2}
          stroke={color}
          strokeWidth={sw}
          strokeDasharray={dashArray}
        />
      </svg>
    );
  }

  if (el.type === "LOGO" || el.type === "IMAGE") {
    const src =
      el.type === "LOGO"
        ? logoUrl
        : el.assetId
          ? assetUrls[el.assetId] || null
          : null;
    const padStyle: React.CSSProperties = {
      paddingTop: `${(el.paddingTop ?? 0) * scale}px`,
      paddingRight: `${(el.paddingRight ?? 0) * scale}px`,
      paddingBottom: `${(el.paddingBottom ?? 0) * scale}px`,
      paddingLeft: `${(el.paddingLeft ?? 0) * scale}px`,
    };
    const fit =
      el.preserveAspectRatio === false
        ? "fill"
        : el.objectFit === "COVER"
          ? "cover"
          : el.objectFit === "FILL"
            ? "fill"
            : "contain";

    const cx = el.cropX ?? 0;
    const cy = el.cropY ?? 0;
    const cw = el.cropWidth ?? 1;
    const ch = el.cropHeight ?? 1;
    const hasCrop = cx > 0.001 || cy > 0.001 || cw < 0.999 || ch < 0.999;

    return (
      <div style={{ ...boxStyle, ...padStyle, display: "flex", alignItems: "center", justifyContent: "center" }}>
        {src ? (
          hasCrop ? (
            <div style={{ width: "100%", height: "100%", overflow: "hidden", position: "relative" }}>
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={src}
                alt={el.name || el.type}
                draggable={false}
                style={{
                  position: "absolute",
                  width: `${(1 / cw) * 100}%`,
                  height: `${(1 / ch) * 100}%`,
                  left: `${-(cx / cw) * 100}%`,
                  top: `${-(cy / ch) * 100}%`,
                  maxWidth: "none",
                  objectFit: fit,
                  userSelect: "none",
                  pointerEvents: "none",
                }}
              />
            </div>
          ) : (
            /* eslint-disable-next-line @next/next/no-img-element */
            <img
              src={src}
              alt={el.name || el.type}
              draggable={false}
              style={{
                width: "100%",
                height: "100%",
                objectFit: fit,
                userSelect: "none",
                pointerEvents: "none",
              }}
            />
          )
        ) : mode === "edit" ? (
          <div className="flex h-full w-full flex-col items-center justify-center gap-0.5 border border-dashed border-slate-400/70 bg-slate-100/60 text-[9px] font-medium text-slate-500">
            <ImageIcon className="h-3.5 w-3.5 opacity-70" />
            <span className="truncate px-1">{el.type === "LOGO" ? "Logo" : "Image"}</span>
          </div>
        ) : null}
      </div>
    );
  }

  // TEXT element
  const justifyContent =
    el.verticalAlign === "BOTTOM"
      ? "flex-end"
      : el.verticalAlign === "MIDDLE"
        ? "center"
        : "flex-start";
  const textAlign =
    el.textAlign === "CENTER"
      ? "center"
      : el.textAlign === "RIGHT"
        ? "right"
        : el.textAlign === "JUSTIFY"
          ? "justify"
          : "left";

  const textStyle: React.CSSProperties = {
    fontFamily: cssFontFamily(el.fontFamily),
    fontSize: `${(el.fontSize ?? 9) * scale}px`,
    fontWeight: el.bold ? 700 : 400,
    fontStyle: el.italic ? "italic" : "normal",
    textDecoration: el.underline ? "underline" : "none",
    color: el.textColor || "#0F172A",
    lineHeight: el.lineHeight ?? 1.25,
    letterSpacing: el.letterSpacing ? `${el.letterSpacing * scale}px` : undefined,
    textAlign,
    whiteSpace: "pre-wrap",
    wordBreak: "break-word",
    width: "100%",
  };

  const padStyle: React.CSSProperties = {
    paddingTop: `${(el.paddingTop ?? 0) * scale}px`,
    paddingRight: `${(el.paddingRight ?? 0) * scale}px`,
    paddingBottom: `${(el.paddingBottom ?? 0) * scale}px`,
    paddingLeft: `${(el.paddingLeft ?? 0) * scale}px`,
    display: "flex",
    flexDirection: "column",
    justifyContent,
  };

  if (isEditingText) {
    return (
      <div style={{ ...boxStyle, ...padStyle, overflow: "visible" }}>
        <textarea
          autoFocus
          value={el.content ?? ""}
          onChange={(e) => onTextChange?.(e.target.value)}
          onBlur={onTextBlur}
          onKeyDown={(e) => {
            e.stopPropagation();
            if (e.key === "Escape") {
              onTextBlur?.();
            }
          }}
          style={{
            ...textStyle,
            height: "100%",
            resize: "none",
            background: "rgba(255,255,255,0.12)",
            outline: "none",
            border: "none",
            padding: 0,
            margin: 0,
          }}
        />
      </div>
    );
  }

  const rawContent = el.content ?? "";
  const displayed =
    mode === "preview"
      ? resolvePreviewTokens(rawContent, company, pageNumber, pageTotal)
      : rawContent;

  return (
    <div style={{ ...boxStyle, ...padStyle }}>
      <div style={textStyle}>
        {mode === "edit" ? renderTokenHighlightedText(displayed) : displayed}
      </div>
    </div>
  );
}
