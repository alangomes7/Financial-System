"use client";

import React, { useRef } from "react";
import {
  AlignCenter,
  AlignJustify,
  AlignLeft,
  AlignRight,
  Bold,
  Italic,
  Underline,
} from "lucide-react";
import type {
  PdfCanvasElement,
  PdfFontFamily,
  PdfStrokeStyle,
  PdfTextAlign,
  PdfVerticalAlign,
} from "@/types/api";
import { DYNAMIC_TOKENS } from "./canvas-engine";

interface PdfTextEditorProps {
  element: PdfCanvasElement;
  onChange: (patch: Partial<PdfCanvasElement>) => void;
}

export function PdfTextEditor({ element, onChange }: PdfTextEditorProps) {
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  const insertToken = (token: string) => {
    const el = textareaRef.current;
    const current = element.content ?? "";
    if (!el) {
      onChange({ content: current ? `${current} ${token}` : token });
      return;
    }
    const start = el.selectionStart ?? current.length;
    const end = el.selectionEnd ?? current.length;
    const next = current.slice(0, start) + token + current.slice(end);
    onChange({ content: next });
    requestAnimationFrame(() => {
      el.focus();
      const pos = start + token.length;
      el.setSelectionRange(pos, pos);
    });
  };

  return (
    <div className="space-y-3 text-xs">
      <div className="space-y-1">
        <label className="font-semibold text-slate-700">Text Content</label>
        <textarea
          ref={textareaRef}
          rows={3}
          value={element.content ?? ""}
          onChange={(e) => onChange({ content: e.target.value })}
          placeholder="Type text or insert a dynamic field below..."
          className="w-full rounded-lg border border-slate-300 px-2.5 py-1.5 font-mono text-[11px] focus:border-indigo-500 focus:outline-none"
        />
        <div className="pt-1">
          <p className="mb-1 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
            Insert Dynamic Field
          </p>
          <div className="flex max-h-24 flex-wrap gap-1 overflow-y-auto pr-1">
            {DYNAMIC_TOKENS.map((tok) => (
              <button
                key={tok.token}
                type="button"
                onClick={() => insertToken(tok.token)}
                title={tok.token}
                className="rounded border border-indigo-200 bg-indigo-50 px-1.5 py-0.5 text-[10px] font-medium text-indigo-700 hover:bg-indigo-100"
              >
                {tok.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Typography */}
      <div className="grid grid-cols-2 gap-2">
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Font</span>
          <select
            value={element.fontFamily || "HELVETICA"}
            onChange={(e) => onChange({ fontFamily: e.target.value as PdfFontFamily })}
            className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
          >
            <option value="HELVETICA">Helvetica (Sans)</option>
            <option value="TIMES_ROMAN">Times Roman (Serif)</option>
            <option value="COURIER">Courier (Mono)</option>
          </select>
        </label>
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Size (pt)</span>
          <input
            type="number"
            min={6}
            max={72}
            step={0.5}
            value={element.fontSize ?? 9}
            onChange={(e) => onChange({ fontSize: Math.max(6, Math.min(72, Number(e.target.value) || 9)) })}
            className="w-full rounded-lg border border-slate-300 px-2 py-1 text-[11px] tabular-nums"
          />
        </label>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => onChange({ bold: !element.bold })}
            title="Bold"
            className={`rounded-md border p-1.5 ${
              element.bold
                ? "border-indigo-500 bg-indigo-50 text-indigo-700"
                : "border-slate-200 bg-white text-slate-600"
            }`}
          >
            <Bold className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={() => onChange({ italic: !element.italic })}
            title="Italic"
            className={`rounded-md border p-1.5 ${
              element.italic
                ? "border-indigo-500 bg-indigo-50 text-indigo-700"
                : "border-slate-200 bg-white text-slate-600"
            }`}
          >
            <Italic className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={() => onChange({ underline: !element.underline })}
            title="Underline"
            className={`rounded-md border p-1.5 ${
              element.underline
                ? "border-indigo-500 bg-indigo-50 text-indigo-700"
                : "border-slate-200 bg-white text-slate-600"
            }`}
          >
            <Underline className="h-3.5 w-3.5" />
          </button>
        </div>

        <div className="flex items-center gap-1">
          {(
            [
              ["LEFT", AlignLeft],
              ["CENTER", AlignCenter],
              ["RIGHT", AlignRight],
              ["JUSTIFY", AlignJustify],
            ] as Array<[PdfTextAlign, typeof AlignLeft]>
          ).map(([val, Icon]) => (
            <button
              key={val}
              type="button"
              onClick={() => onChange({ textAlign: val })}
              title={`Align ${val}`}
              className={`rounded-md border p-1.5 ${
                (element.textAlign || "LEFT") === val
                  ? "border-indigo-500 bg-indigo-50 text-indigo-700"
                  : "border-slate-200 bg-white text-slate-600"
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
            </button>
          ))}
        </div>
      </div>

      {/* Vertical align, line height, letter spacing */}
      <div className="grid grid-cols-3 gap-2">
        <label className="space-y-1">
          <span className="text-[10px] font-medium text-slate-500">V-Align</span>
          <select
            value={element.verticalAlign || "MIDDLE"}
            onChange={(e) => onChange({ verticalAlign: e.target.value as PdfVerticalAlign })}
            className="w-full rounded-lg border border-slate-300 bg-white px-1.5 py-1 text-[11px]"
          >
            <option value="TOP">Top</option>
            <option value="MIDDLE">Middle</option>
            <option value="BOTTOM">Bottom</option>
          </select>
        </label>
        <label className="space-y-1">
          <span className="text-[10px] font-medium text-slate-500">Line H</span>
          <input
            type="number"
            min={0.8}
            max={3}
            step={0.05}
            value={element.lineHeight ?? 1.25}
            onChange={(e) => onChange({ lineHeight: Number(e.target.value) || 1.25 })}
            className="w-full rounded-lg border border-slate-300 px-1.5 py-1 text-[11px] tabular-nums"
          />
        </label>
        <label className="space-y-1">
          <span className="text-[10px] font-medium text-slate-500">Tracking</span>
          <input
            type="number"
            min={-2}
            max={15}
            step={0.25}
            value={element.letterSpacing ?? 0}
            onChange={(e) => onChange({ letterSpacing: Number(e.target.value) || 0 })}
            className="w-full rounded-lg border border-slate-300 px-1.5 py-1 text-[11px] tabular-nums"
          />
        </label>
      </div>

      {/* Colors */}
      <div className="grid grid-cols-2 gap-2">
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Text Color</span>
          <div className="flex items-center gap-1.5">
            <input
              type="color"
              value={element.textColor || "#0F172A"}
              onChange={(e) => onChange({ textColor: e.target.value.toUpperCase() })}
              className="h-7 w-9 cursor-pointer rounded border border-slate-300"
            />
            <input
              type="text"
              maxLength={7}
              value={element.textColor || "#0F172A"}
              onChange={(e) => onChange({ textColor: e.target.value })}
              className="w-full rounded-md border border-slate-300 px-1.5 py-1 font-mono text-[10px] uppercase"
            />
          </div>
        </label>
        <label className="space-y-1">
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-medium text-slate-600">Background</span>
            {element.backgroundColor && (
              <button
                type="button"
                onClick={() => onChange({ backgroundColor: null })}
                className="text-[10px] text-rose-600 hover:underline"
              >
                Clear
              </button>
            )}
          </div>
          <div className="flex items-center gap-1.5">
            <input
              type="color"
              value={element.backgroundColor || "#FFFFFF"}
              onChange={(e) => onChange({ backgroundColor: e.target.value.toUpperCase() })}
              className="h-7 w-9 cursor-pointer rounded border border-slate-300"
            />
            <input
              type="text"
              maxLength={7}
              placeholder="None"
              value={element.backgroundColor || ""}
              onChange={(e) => onChange({ backgroundColor: e.target.value || null })}
              className="w-full rounded-md border border-slate-300 px-1.5 py-1 font-mono text-[10px] uppercase"
            />
          </div>
        </label>
      </div>

      {/* Border & Padding */}
      <div className="space-y-2 border-t border-slate-100 pt-2">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">
          Border &amp; Padding
        </p>
        <div className="grid grid-cols-3 gap-2">
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Color</span>
            <input
              type="color"
              value={element.borderColor || "#CBD5E1"}
              onChange={(e) => onChange({ borderColor: e.target.value.toUpperCase() })}
              className="h-7 w-full cursor-pointer rounded border border-slate-300"
            />
          </label>
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Width</span>
            <input
              type="number"
              min={0}
              max={16}
              step={0.5}
              value={element.borderWidth ?? 0}
              onChange={(e) => onChange({ borderWidth: Number(e.target.value) || 0 })}
              className="w-full rounded-md border border-slate-300 px-1.5 py-1 text-[11px]"
            />
          </label>
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Style</span>
            <select
              value={element.borderStyle || "SOLID"}
              onChange={(e) => onChange({ borderStyle: e.target.value as PdfStrokeStyle })}
              className="w-full rounded-md border border-slate-300 bg-white px-1 py-1 text-[10px]"
            >
              <option value="SOLID">Solid</option>
              <option value="DASHED">Dashed</option>
              <option value="DOTTED">Dotted</option>
            </select>
          </label>
        </div>
        <div className="grid grid-cols-4 gap-1.5">
          {(
            [
              ["paddingTop", "Top"],
              ["paddingRight", "Right"],
              ["paddingBottom", "Bot"],
              ["paddingLeft", "Left"],
            ] as Array<[keyof PdfCanvasElement, string]>
          ).map(([key, label]) => (
            <label key={key} className="space-y-0.5">
              <span className="text-[9px] text-slate-400">{label}</span>
              <input
                type="number"
                min={0}
                max={60}
                value={(element[key] as number | null | undefined) ?? 0}
                onChange={(e) => onChange({ [key]: Math.max(0, Number(e.target.value) || 0) })}
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px] tabular-nums"
              />
            </label>
          ))}
        </div>
      </div>
    </div>
  );
}
