"use client";

import React from "react";
import type { PdfDesignDocument, PdfPageOrientation, PdfPageSize } from "@/types/api";
import { DEFAULT_MARGIN_H, DEFAULT_MARGIN_V } from "./canvas-engine";

interface PdfPageSettingsProps {
  activeRegion: "header" | "footer";
  pageSize: PdfPageSize;
  pageOrientation: PdfPageOrientation;
  headerEnabled: boolean;
  footerEnabled: boolean;
  activeDoc: PdfDesignDocument;
  onChangePage: (patch: {
    pageSize?: PdfPageSize;
    pageOrientation?: PdfPageOrientation;
    headerEnabled?: boolean;
    footerEnabled?: boolean;
  }) => void;
  onChangeDoc: (patch: Partial<PdfDesignDocument>) => void;
}

export function PdfPageSettings({
  activeRegion,
  pageSize,
  pageOrientation,
  headerEnabled,
  footerEnabled,
  activeDoc,
  onChangePage,
  onChangeDoc,
}: PdfPageSettingsProps) {
  return (
    <div className="space-y-3 text-xs">
      <div className="grid grid-cols-2 gap-2">
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Page Size</span>
          <select
            value={pageSize}
            onChange={(e) => onChangePage({ pageSize: e.target.value as PdfPageSize })}
            className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
          >
            <option value="A4">A4</option>
            <option value="LETTER">Letter</option>
            <option value="LEGAL">Legal</option>
          </select>
        </label>
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Orientation</span>
          <select
            value={pageOrientation}
            onChange={(e) =>
              onChangePage({ pageOrientation: e.target.value as PdfPageOrientation })
            }
            className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
          >
            <option value="PORTRAIT">Portrait</option>
            <option value="LANDSCAPE">Landscape</option>
          </select>
        </label>
      </div>

      <div className="flex items-center gap-4">
        <label className="flex items-center gap-1.5 font-medium text-slate-700">
          <input
            type="checkbox"
            checked={headerEnabled}
            onChange={(e) => onChangePage({ headerEnabled: e.target.checked })}
          />
          <span>Header</span>
        </label>
        <label className="flex items-center gap-1.5 font-medium text-slate-700">
          <input
            type="checkbox"
            checked={footerEnabled}
            onChange={(e) => onChangePage({ footerEnabled: e.target.checked })}
          />
          <span>Footer</span>
        </label>
      </div>

      <div className="space-y-1.5 border-t border-slate-100 pt-2">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">
          Page Margins (pt)
        </p>
        <div className="grid grid-cols-4 gap-1.5">
          {(
            [
              ["marginTop", "Top", DEFAULT_MARGIN_V],
              ["marginRight", "Right", DEFAULT_MARGIN_H],
              ["marginBottom", "Bot", DEFAULT_MARGIN_V],
              ["marginLeft", "Left", DEFAULT_MARGIN_H],
            ] as Array<[keyof PdfDesignDocument, string, number]>
          ).map(([key, label, def]) => (
            <label key={key} className="space-y-0.5">
              <span className="text-[9px] text-slate-400">{label}</span>
              <input
                type="number"
                min={0}
                max={144}
                value={(activeDoc[key] as number | null | undefined) ?? def}
                onChange={(e) =>
                  onChangeDoc({ [key]: Math.max(0, Math.min(144, Number(e.target.value) || 0)) })
                }
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px] tabular-nums"
              />
            </label>
          ))}
        </div>
      </div>

      <div className="space-y-2 border-t border-slate-100 pt-2">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">
          {activeRegion === "header" ? "Header Region" : "Footer Region"}
        </p>
        <div className="grid grid-cols-2 gap-2">
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Height (pt)</span>
            <input
              type="number"
              min={20}
              max={360}
              value={activeDoc.height}
              onChange={(e) =>
                onChangeDoc({
                  height: Math.max(20, Math.min(360, Number(e.target.value) || 40)),
                })
              }
              className="w-full rounded border border-slate-300 px-2 py-1 text-[11px] tabular-nums"
            />
          </label>
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Background</span>
            <div className="flex items-center gap-1">
              <input
                type="color"
                value={activeDoc.backgroundColor || "#FFFFFF"}
                onChange={(e) => onChangeDoc({ backgroundColor: e.target.value.toUpperCase() })}
                className="h-7 w-8 cursor-pointer rounded border border-slate-300"
              />
              <input
                type="text"
                maxLength={7}
                value={activeDoc.backgroundColor || "#FFFFFF"}
                onChange={(e) => onChangeDoc({ backgroundColor: e.target.value })}
                className="w-full rounded border border-slate-300 px-1 py-1 font-mono text-[10px] uppercase"
              />
            </div>
          </label>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Top Border (pt)</span>
            <div className="flex items-center gap-1">
              <input
                type="color"
                value={activeDoc.borderTopColor || "#CBD5E1"}
                onChange={(e) => onChangeDoc({ borderTopColor: e.target.value.toUpperCase() })}
                className="h-6 w-7 cursor-pointer rounded border border-slate-300"
              />
              <input
                type="number"
                min={0}
                max={16}
                step={0.25}
                value={activeDoc.borderTopWidth ?? 0}
                onChange={(e) => onChangeDoc({ borderTopWidth: Number(e.target.value) || 0 })}
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px] tabular-nums"
              />
            </div>
          </label>
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Bottom Border (pt)</span>
            <div className="flex items-center gap-1">
              <input
                type="color"
                value={activeDoc.borderBottomColor || "#4F46E5"}
                onChange={(e) => onChangeDoc({ borderBottomColor: e.target.value.toUpperCase() })}
                className="h-6 w-7 cursor-pointer rounded border border-slate-300"
              />
              <input
                type="number"
                min={0}
                max={16}
                step={0.25}
                value={activeDoc.borderBottomWidth ?? 0}
                onChange={(e) => onChangeDoc({ borderBottomWidth: Number(e.target.value) || 0 })}
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px] tabular-nums"
              />
            </div>
          </label>
        </div>
      </div>
    </div>
  );
}
