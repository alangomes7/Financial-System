"use client";

import React from "react";
import type { PdfCanvasElement, PdfLineDirection, PdfStrokeStyle } from "@/types/api";

interface PdfShapeEditorProps {
  element: PdfCanvasElement;
  onChange: (patch: Partial<PdfCanvasElement>) => void;
}

export function PdfShapeEditor({ element, onChange }: PdfShapeEditorProps) {
  if (element.type === "LINE") {
    return (
      <div className="space-y-3 text-xs">
        <div className="grid grid-cols-2 gap-2">
          <label className="space-y-1">
            <span className="text-[11px] font-medium text-slate-600">Direction</span>
            <select
              value={element.lineDirection || "HORIZONTAL"}
              onChange={(e) => onChange({ lineDirection: e.target.value as PdfLineDirection })}
              className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
            >
              <option value="HORIZONTAL">Horizontal</option>
              <option value="VERTICAL">Vertical</option>
              <option value="DIAGONAL">Diagonal</option>
            </select>
          </label>
          <label className="space-y-1">
            <span className="text-[11px] font-medium text-slate-600">Style</span>
            <select
              value={element.strokeStyle || "SOLID"}
              onChange={(e) => onChange({ strokeStyle: e.target.value as PdfStrokeStyle })}
              className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
            >
              <option value="SOLID">Solid</option>
              <option value="DASHED">Dashed</option>
              <option value="DOTTED">Dotted</option>
            </select>
          </label>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <label className="space-y-1">
            <span className="text-[11px] font-medium text-slate-600">Line Color</span>
            <div className="flex items-center gap-1.5">
              <input
                type="color"
                value={element.strokeColor || "#CBD5E1"}
                onChange={(e) => onChange({ strokeColor: e.target.value.toUpperCase() })}
                className="h-7 w-9 cursor-pointer rounded border border-slate-300"
              />
              <input
                type="text"
                maxLength={7}
                value={element.strokeColor || "#CBD5E1"}
                onChange={(e) => onChange({ strokeColor: e.target.value })}
                className="w-full rounded border border-slate-300 px-1.5 py-1 font-mono text-[10px] uppercase"
              />
            </div>
          </label>
          <label className="space-y-1">
            <span className="text-[11px] font-medium text-slate-600">Thickness (pt)</span>
            <input
              type="number"
              min={0.5}
              max={16}
              step={0.5}
              value={element.strokeWidth ?? 1.5}
              onChange={(e) => onChange({ strokeWidth: Math.max(0.5, Number(e.target.value) || 1) })}
              className="w-full rounded border border-slate-300 px-2 py-1 text-[11px] tabular-nums"
            />
          </label>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-3 text-xs">
      <div className="grid grid-cols-2 gap-2">
        <label className="space-y-1">
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-medium text-slate-600">Fill Color</span>
            {element.backgroundColor && (
              <button
                type="button"
                onClick={() => onChange({ backgroundColor: null })}
                className="text-[10px] text-rose-600 hover:underline"
              >
                None
              </button>
            )}
          </div>
          <div className="flex items-center gap-1.5">
            <input
              type="color"
              value={element.backgroundColor || "#EEF2FF"}
              onChange={(e) => onChange({ backgroundColor: e.target.value.toUpperCase() })}
              className="h-7 w-9 cursor-pointer rounded border border-slate-300"
            />
            <input
              type="text"
              maxLength={7}
              placeholder="None"
              value={element.backgroundColor || ""}
              onChange={(e) => onChange({ backgroundColor: e.target.value || null })}
              className="w-full rounded border border-slate-300 px-1.5 py-1 font-mono text-[10px] uppercase"
            />
          </div>
        </label>
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Border Color</span>
          <div className="flex items-center gap-1.5">
            <input
              type="color"
              value={element.borderColor || "#6366F1"}
              onChange={(e) => onChange({ borderColor: e.target.value.toUpperCase() })}
              className="h-7 w-9 cursor-pointer rounded border border-slate-300"
            />
            <input
              type="text"
              maxLength={7}
              value={element.borderColor || "#6366F1"}
              onChange={(e) => onChange({ borderColor: e.target.value })}
              className="w-full rounded border border-slate-300 px-1.5 py-1 font-mono text-[10px] uppercase"
            />
          </div>
        </label>
      </div>

      <div className="grid grid-cols-3 gap-2">
        <label className="space-y-1">
          <span className="text-[10px] text-slate-500">Border W</span>
          <input
            type="number"
            min={0}
            max={16}
            step={0.5}
            value={element.borderWidth ?? 0}
            onChange={(e) => onChange({ borderWidth: Number(e.target.value) || 0 })}
            className="w-full rounded border border-slate-300 px-1.5 py-1 text-[11px] tabular-nums"
          />
        </label>
        <label className="space-y-1">
          <span className="text-[10px] text-slate-500">Style</span>
          <select
            value={element.borderStyle || "SOLID"}
            onChange={(e) => onChange({ borderStyle: e.target.value as PdfStrokeStyle })}
            className="w-full rounded border border-slate-300 bg-white px-1 py-1 text-[10px]"
          >
            <option value="SOLID">Solid</option>
            <option value="DASHED">Dashed</option>
            <option value="DOTTED">Dotted</option>
          </select>
        </label>
        {element.type === "RECTANGLE" && (
          <label className="space-y-1">
            <span className="text-[10px] text-slate-500">Radius</span>
            <input
              type="number"
              min={0}
              max={100}
              value={element.borderRadius ?? 0}
              onChange={(e) => onChange({ borderRadius: Math.max(0, Number(e.target.value) || 0) })}
              className="w-full rounded border border-slate-300 px-1.5 py-1 text-[11px] tabular-nums"
            />
          </label>
        )}
      </div>

      {/* Shadow */}
      <div className="space-y-2 border-t border-slate-100 pt-2">
        <label className="flex items-center gap-2 font-medium text-slate-700">
          <input
            type="checkbox"
            checked={Boolean(element.shadowEnabled)}
            onChange={(e) => onChange({ shadowEnabled: e.target.checked })}
          />
          <span>Drop Shadow</span>
        </label>
        {element.shadowEnabled && (
          <div className="grid grid-cols-3 gap-1.5">
            <label className="space-y-0.5">
              <span className="text-[9px] text-slate-400">Color</span>
              <input
                type="color"
                value={element.shadowColor || "#0F172A"}
                onChange={(e) => onChange({ shadowColor: e.target.value.toUpperCase() })}
                className="h-6 w-full cursor-pointer rounded border border-slate-300"
              />
            </label>
            <label className="space-y-0.5">
              <span className="text-[9px] text-slate-400">Offset X</span>
              <input
                type="number"
                min={-24}
                max={24}
                value={element.shadowOffsetX ?? 1}
                onChange={(e) => onChange({ shadowOffsetX: Number(e.target.value) || 0 })}
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px]"
              />
            </label>
            <label className="space-y-0.5">
              <span className="text-[9px] text-slate-400">Offset Y</span>
              <input
                type="number"
                min={-24}
                max={24}
                value={element.shadowOffsetY ?? 2}
                onChange={(e) => onChange({ shadowOffsetY: Number(e.target.value) || 0 })}
                className="w-full rounded border border-slate-300 px-1 py-0.5 text-[10px]"
              />
            </label>
          </div>
        )}
      </div>
    </div>
  );
}
