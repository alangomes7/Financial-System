"use client";

import React, { useRef, useState } from "react";
import {
  AlignCenter,
  AlignLeft,
  AlignRight,
  Bold,
  Circle,
  ClipboardPaste,
  Copy,
  Eye,
  Grid3X3,
  Image as ImageIcon,
  Italic,
  LayoutTemplate,
  Magnet,
  Minus,
  Redo2,
  RotateCcw,
  Ruler,
  Save,
  Sparkles,
  Square,
  Trash2,
  Type,
  Underline,
  Undo2,
  ZoomIn,
  ZoomOut,
} from "lucide-react";
import type {
  PdfCanvasElement,
  PdfDesignDocument,
  PdfElementType,
  PdfFontFamily,
  PdfPageOrientation,
  PdfPageSize,
  PdfTextAlign,
} from "@/types/api";
import {
  DYNAMIC_TOKENS,
  FOOTER_LAYOUT_PRESETS,
  HEADER_LAYOUT_PRESETS,
} from "./canvas-engine";

interface PdfEditorToolbarProps {
  activeRegion: "header" | "footer";
  pageSize: PdfPageSize;
  pageOrientation: PdfPageOrientation;
  selectedSingle: PdfCanvasElement | null;
  selectedCount: number;
  canUndo: boolean;
  canRedo: boolean;
  canPaste: boolean;
  zoom: number;
  showRulers: boolean;
  showGrid: boolean;
  snapEnabled: boolean;
  dirty: boolean;
  saving: boolean;
  onAddElement: (type: PdfElementType, overrides?: Partial<PdfCanvasElement>) => void;
  onInsertImageFile: (file: File) => void;
  onUpdateSelected: (patch: Partial<PdfCanvasElement>) => void;
  onUndo: () => void;
  onRedo: () => void;
  onCopy: () => void;
  onPaste: () => void;
  onDuplicate: () => void;
  onDelete: () => void;
  onZoomChange: (zoom: number) => void;
  onToggleRulers: () => void;
  onToggleGrid: () => void;
  onToggleSnap: () => void;
  onApplyPreset: (design: PdfDesignDocument) => void;
  onReset: () => void;
  onOpenPreview: () => void;
  onSave: () => void;
}

export function PdfEditorToolbar({
  activeRegion,
  pageSize,
  pageOrientation,
  selectedSingle,
  selectedCount,
  canUndo,
  canRedo,
  canPaste,
  zoom,
  showRulers,
  showGrid,
  snapEnabled,
  dirty,
  saving,
  onAddElement,
  onInsertImageFile,
  onUpdateSelected,
  onUndo,
  onRedo,
  onCopy,
  onPaste,
  onDuplicate,
  onDelete,
  onZoomChange,
  onToggleRulers,
  onToggleGrid,
  onToggleSnap,
  onApplyPreset,
  onReset,
  onOpenPreview,
  onSave,
}: PdfEditorToolbarProps) {
  const imageInputRef = useRef<HTMLInputElement | null>(null);
  const [openMenu, setOpenMenu] = useState<"tokens" | "shapes" | "layouts" | null>(null);

  const presets = activeRegion === "header" ? HEADER_LAYOUT_PRESETS : FOOTER_LAYOUT_PRESETS;

  return (
    <div className="space-y-2 rounded-xl border border-slate-200 bg-white p-2.5 shadow-xs">
      {/* Row 1: Insertion + History + View + Primary Actions */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1">
          <button
            type="button"
            onClick={() => onAddElement("TEXT")}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-[11px] font-semibold text-slate-700 hover:bg-slate-100"
          >
            <Type className="h-3.5 w-3.5" />
            <span>Text</span>
          </button>

          {/* Dynamic Field Dropdown */}
          <div className="relative">
            <button
              type="button"
              onClick={() => setOpenMenu((m) => (m === "tokens" ? null : "tokens"))}
              className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-[11px] font-semibold text-indigo-700 hover:bg-indigo-100"
            >
              <Sparkles className="h-3.5 w-3.5" />
              <span>Dynamic Field</span>
            </button>
            {openMenu === "tokens" && (
              <div className="absolute left-0 top-full z-40 mt-1 w-64 rounded-xl border border-slate-200 bg-white p-2 shadow-lg">
                <p className="mb-1.5 px-1 text-[10px] font-bold uppercase tracking-wide text-slate-400">
                  Insert Live Company / Page Field
                </p>
                <div className="grid max-h-60 grid-cols-1 gap-0.5 overflow-y-auto">
                  {DYNAMIC_TOKENS.map((tok) => (
                    <button
                      key={tok.token}
                      type="button"
                      onClick={() => {
                        onAddElement("TEXT", {
                          name: tok.label,
                          content: tok.token,
                          fontSize: tok.token === "{{company.name}}" ? 12 : 8.5,
                          bold: tok.token === "{{company.name}}",
                        });
                        setOpenMenu(null);
                      }}
                      className="flex items-center justify-between rounded-md px-2 py-1 text-left text-[11px] hover:bg-indigo-50"
                    >
                      <span className="font-medium text-slate-700">{tok.label}</span>
                      <code className="text-[9px] text-indigo-600">{tok.token}</code>
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => onAddElement("LOGO")}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-[11px] font-semibold text-slate-700 hover:bg-slate-100"
          >
            <ImageIcon className="h-3.5 w-3.5 text-indigo-600" />
            <span>Logo</span>
          </button>

          <button
            type="button"
            onClick={() => imageInputRef.current?.click()}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-[11px] font-semibold text-slate-700 hover:bg-slate-100"
          >
            <ImageIcon className="h-3.5 w-3.5 text-emerald-600" />
            <span>Image</span>
          </button>
          <input
            ref={imageInputRef}
            type="file"
            accept="image/png,image/jpeg,image/svg+xml,.png,.jpg,.jpeg,.svg"
            onChange={(e) => {
              const f = e.target.files?.[0];
              e.target.value = "";
              if (f) onInsertImageFile(f);
            }}
            className="hidden"
          />

          {/* Shapes Dropdown */}
          <div className="relative">
            <button
              type="button"
              onClick={() => setOpenMenu((m) => (m === "shapes" ? null : "shapes"))}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-[11px] font-semibold text-slate-700 hover:bg-slate-100"
            >
              <Square className="h-3.5 w-3.5" />
              <span>Shapes</span>
            </button>
            {openMenu === "shapes" && (
              <div className="absolute left-0 top-full z-40 mt-1 w-44 rounded-xl border border-slate-200 bg-white p-1.5 shadow-lg">
                <button
                  type="button"
                  onClick={() => {
                    onAddElement("RECTANGLE");
                    setOpenMenu(null);
                  }}
                  className="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Square className="h-3.5 w-3.5" />
                  Rectangle
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onAddElement("CIRCLE");
                    setOpenMenu(null);
                  }}
                  className="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Circle className="h-3.5 w-3.5" />
                  Circle / Ellipse
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onAddElement("LINE", { name: "Horizontal Line", lineDirection: "HORIZONTAL", height: 4 });
                    setOpenMenu(null);
                  }}
                  className="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Minus className="h-3.5 w-3.5" />
                  Horizontal Line
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onAddElement("LINE", {
                      name: "Vertical Line",
                      lineDirection: "VERTICAL",
                      width: 4,
                      height: 44,
                    });
                    setOpenMenu(null);
                  }}
                  className="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Minus className="h-3.5 w-3.5 rotate-90" />
                  Vertical Line
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onAddElement("RECTANGLE", {
                      name: "Accent Bar",
                      x: 0,
                      y: 0,
                      width: 6,
                      height: 60,
                      backgroundColor: "#4F46E5",
                      borderWidth: 0,
                      borderRadius: 0,
                    });
                    setOpenMenu(null);
                  }}
                  className="flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Square className="h-3.5 w-3.5 fill-indigo-600 text-indigo-600" />
                  Accent Section
                </button>
              </div>
            )}
          </div>

          {/* Starting Layouts */}
          <div className="relative">
            <button
              type="button"
              onClick={() => setOpenMenu((m) => (m === "layouts" ? null : "layouts"))}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-[11px] font-semibold text-slate-600 hover:bg-slate-50"
            >
              <LayoutTemplate className="h-3.5 w-3.5" />
              <span>Starting Layouts</span>
            </button>
            {openMenu === "layouts" && (
              <div className="absolute left-0 top-full z-40 mt-1 w-64 rounded-xl border border-slate-200 bg-white p-2 shadow-lg">
                <p className="mb-1.5 px-1 text-[10px] font-bold uppercase tracking-wide text-slate-400">
                  Optional Starting Points
                </p>
                {presets.map((preset) => (
                  <button
                    key={preset.id}
                    type="button"
                    onClick={() => {
                      onApplyPreset(preset.build(pageSize, pageOrientation));
                      setOpenMenu(null);
                    }}
                    className="w-full rounded-lg px-2 py-1.5 text-left hover:bg-slate-50"
                  >
                    <p className="text-[11px] font-semibold text-slate-800">{preset.name}</p>
                    <p className="text-[10px] text-slate-500">{preset.description}</p>
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Right actions */}
        <div className="flex flex-wrap items-center gap-1">
          <button
            type="button"
            title="Undo (Ctrl+Z)"
            disabled={!canUndo}
            onClick={onUndo}
            className="rounded-lg border border-slate-200 p-1.5 text-slate-600 hover:bg-slate-50 disabled:opacity-35"
          >
            <Undo2 className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            title="Redo (Ctrl+Y)"
            disabled={!canRedo}
            onClick={onRedo}
            className="rounded-lg border border-slate-200 p-1.5 text-slate-600 hover:bg-slate-50 disabled:opacity-35"
          >
            <Redo2 className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            title="Reset to default"
            onClick={onReset}
            className="rounded-lg border border-slate-200 p-1.5 text-slate-600 hover:bg-slate-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={onOpenPreview}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-[11px] font-semibold text-slate-700 hover:bg-slate-50"
          >
            <Eye className="h-3.5 w-3.5" />
            <span>Preview</span>
          </button>
          <button
            type="button"
            disabled={saving}
            onClick={onSave}
            className={`inline-flex items-center gap-1 rounded-lg px-3 py-1.5 text-[11px] font-semibold text-white transition disabled:opacity-50 ${
              dirty ? "bg-indigo-600 hover:bg-indigo-700" : "bg-slate-800 hover:bg-slate-900"
            }`}
          >
            <Save className="h-3.5 w-3.5" />
            <span>{saving ? "Saving..." : dirty ? "Save*" : "Saved"}</span>
          </button>
        </div>
      </div>

      {/* Row 2: Contextual formatting + Zoom/Rulers/Grid */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2">
        <div className="flex flex-wrap items-center gap-1.5 text-[11px]">
          {selectedSingle?.type === "TEXT" && (
            <>
              <select
                value={selectedSingle.fontFamily || "HELVETICA"}
                onChange={(e) => onUpdateSelected({ fontFamily: e.target.value as PdfFontFamily })}
                className="rounded-md border border-slate-200 bg-white px-1.5 py-1 text-[11px]"
              >
                <option value="HELVETICA">Helvetica</option>
                <option value="TIMES_ROMAN">Times</option>
                <option value="COURIER">Courier</option>
              </select>
              <input
                type="number"
                min={6}
                max={72}
                step={0.5}
                value={selectedSingle.fontSize ?? 9}
                onChange={(e) => onUpdateSelected({ fontSize: Number(e.target.value) || 9 })}
                className="w-12 rounded-md border border-slate-200 px-1.5 py-1 text-[11px] tabular-nums"
              />
              <button
                type="button"
                onClick={() => onUpdateSelected({ bold: !selectedSingle.bold })}
                className={`rounded border p-1 ${selectedSingle.bold ? "border-indigo-400 bg-indigo-50 text-indigo-700" : "border-slate-200"}`}
              >
                <Bold className="h-3.5 w-3.5" />
              </button>
              <button
                type="button"
                onClick={() => onUpdateSelected({ italic: !selectedSingle.italic })}
                className={`rounded border p-1 ${selectedSingle.italic ? "border-indigo-400 bg-indigo-50 text-indigo-700" : "border-slate-200"}`}
              >
                <Italic className="h-3.5 w-3.5" />
              </button>
              <button
                type="button"
                onClick={() => onUpdateSelected({ underline: !selectedSingle.underline })}
                className={`rounded border p-1 ${selectedSingle.underline ? "border-indigo-400 bg-indigo-50 text-indigo-700" : "border-slate-200"}`}
              >
                <Underline className="h-3.5 w-3.5" />
              </button>
              <input
                type="color"
                title="Text Color"
                value={selectedSingle.textColor || "#0F172A"}
                onChange={(e) => onUpdateSelected({ textColor: e.target.value.toUpperCase() })}
                className="h-6 w-7 cursor-pointer rounded border border-slate-200"
              />
              {(
                [
                  ["LEFT", AlignLeft],
                  ["CENTER", AlignCenter],
                  ["RIGHT", AlignRight],
                ] as Array<[PdfTextAlign, typeof AlignLeft]>
              ).map(([al, Icon]) => (
                <button
                  key={al}
                  type="button"
                  onClick={() => onUpdateSelected({ textAlign: al })}
                  className={`rounded border p-1 ${(selectedSingle.textAlign || "LEFT") === al ? "border-indigo-400 bg-indigo-50 text-indigo-700" : "border-slate-200"}`}
                >
                  <Icon className="h-3.5 w-3.5" />
                </button>
              ))}
            </>
          )}

          {selectedCount > 0 && (
            <div className="flex items-center gap-1 border-l border-slate-200 pl-2">
              <button
                type="button"
                title="Copy (Ctrl+C)"
                onClick={onCopy}
                className="rounded border border-slate-200 p-1 text-slate-600 hover:bg-slate-50"
              >
                <Copy className="h-3.5 w-3.5" />
              </button>
              {canPaste && (
                <button
                  type="button"
                  title="Paste (Ctrl+V)"
                  onClick={onPaste}
                  className="rounded border border-slate-200 p-1 text-slate-600 hover:bg-slate-50"
                >
                  <ClipboardPaste className="h-3.5 w-3.5" />
                </button>
              )}
              <button
                type="button"
                title="Duplicate (Ctrl+D)"
                onClick={onDuplicate}
                className="rounded border border-slate-200 px-1.5 py-0.5 text-[10px] font-semibold text-slate-600 hover:bg-slate-50"
              >
                Duplicate
              </button>
              <button
                type="button"
                title="Delete"
                onClick={onDelete}
                className="rounded border border-rose-200 p-1 text-rose-600 hover:bg-rose-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
            </div>
          )}

          {selectedCount === 0 && (
            <span className="text-[11px] text-slate-400">
              Click elements to select, double-click text to edit, drag to position freely.
            </span>
          )}
        </div>

        {/* View toggles & zoom */}
        <div className="flex items-center gap-1.5 text-[11px]">
          <button
            type="button"
            title="Toggle Rulers"
            onClick={onToggleRulers}
            className={`rounded border p-1 ${showRulers ? "border-indigo-300 bg-indigo-50 text-indigo-700" : "border-slate-200 text-slate-500"}`}
          >
            <Ruler className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            title="Toggle Grid"
            onClick={onToggleGrid}
            className={`rounded border p-1 ${showGrid ? "border-indigo-300 bg-indigo-50 text-indigo-700" : "border-slate-200 text-slate-500"}`}
          >
            <Grid3X3 className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            title="Toggle Smart Snap Guides"
            onClick={onToggleSnap}
            className={`rounded border p-1 ${snapEnabled ? "border-indigo-300 bg-indigo-50 text-indigo-700" : "border-slate-200 text-slate-500"}`}
          >
            <Magnet className="h-3.5 w-3.5" />
          </button>
          <div className="ml-1 flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-1 py-0.5">
            <button
              type="button"
              onClick={() => onZoomChange(Math.max(0.5, Math.round((zoom - 0.1) * 10) / 10))}
              className="rounded p-0.5 text-slate-600 hover:bg-slate-200"
            >
              <ZoomOut className="h-3 w-3" />
            </button>
            <span className="w-10 text-center text-[10px] font-semibold tabular-nums text-slate-700">
              {Math.round(zoom * 100)}%
            </span>
            <button
              type="button"
              onClick={() => onZoomChange(Math.min(1.5, Math.round((zoom + 0.1) * 10) / 10))}
              className="rounded p-0.5 text-slate-600 hover:bg-slate-200"
            >
              <ZoomIn className="h-3 w-3" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
