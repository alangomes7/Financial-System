"use client";

import React from "react";
import {
  ArrowDown,
  ArrowUp,
  Circle,
  Eye,
  EyeOff,
  Image as ImageIcon,
  Layers,
  Lock,
  Minus,
  Square,
  Trash2,
  Type,
  Unlock,
} from "lucide-react";
import type { PdfCanvasElement } from "@/types/api";
import type { LayerAction } from "./canvas-engine";

interface PdfLayerManagerProps {
  elements: PdfCanvasElement[];
  selectedIds: string[];
  onSelect: (ids: string[]) => void;
  onToggleLock: (id: string) => void;
  onToggleVisible: (id: string) => void;
  onReorder: (id: string, action: LayerAction) => void;
  onDelete: (id: string) => void;
}

function ElementIcon({ type }: { type: PdfCanvasElement["type"] }) {
  switch (type) {
    case "TEXT":
      return <Type className="h-3.5 w-3.5 text-slate-500" />;
    case "LOGO":
    case "IMAGE":
      return <ImageIcon className="h-3.5 w-3.5 text-indigo-500" />;
    case "RECTANGLE":
      return <Square className="h-3.5 w-3.5 text-emerald-600" />;
    case "CIRCLE":
      return <Circle className="h-3.5 w-3.5 text-violet-500" />;
    case "LINE":
      return <Minus className="h-3.5 w-3.5 text-amber-600" />;
  }
}

export function PdfLayerManager({
  elements,
  selectedIds,
  onSelect,
  onToggleLock,
  onToggleVisible,
  onReorder,
  onDelete,
}: PdfLayerManagerProps) {
  const ordered = [...elements].sort((a, b) => (b.zIndex ?? 0) - (a.zIndex ?? 0));

  return (
    <div className="space-y-2">
      <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wide text-slate-500">
        <Layers className="h-3.5 w-3.5" />
        <span>Layers ({ordered.length})</span>
      </div>

      {ordered.length === 0 ? (
        <p className="rounded-lg border border-dashed border-slate-200 py-4 text-center text-[11px] text-slate-400">
          No elements yet. Insert text, logo, images, or shapes above.
        </p>
      ) : (
        <div className="max-h-60 space-y-1 overflow-y-auto pr-0.5">
          {ordered.map((el) => {
            const isSelected = selectedIds.includes(el.id);
            const isHidden = el.visible === false;
            return (
              <div
                key={el.id}
                onClick={(e) => {
                  if (e.shiftKey) {
                    onSelect(
                      isSelected
                        ? selectedIds.filter((id) => id !== el.id)
                        : [...selectedIds, el.id]
                    );
                  } else {
                    onSelect([el.id]);
                  }
                }}
                className={`flex cursor-pointer items-center justify-between gap-1 rounded-lg border px-2 py-1.5 text-[11px] transition ${
                  isSelected
                    ? "border-indigo-400 bg-indigo-50 text-indigo-900"
                    : "border-slate-200 bg-white text-slate-700 hover:bg-slate-50"
                } ${isHidden ? "opacity-50" : ""}`}
              >
                <div className="flex min-w-0 items-center gap-1.5">
                  <ElementIcon type={el.type} />
                  <span className="truncate font-medium">
                    {el.name || (el.type === "TEXT" ? el.content?.slice(0, 18) : el.type)}
                  </span>
                  {el.groupId && (
                    <span className="rounded bg-slate-200 px-1 text-[9px] font-bold text-slate-600">
                      G
                    </span>
                  )}
                </div>

                <div
                  className="flex shrink-0 items-center gap-0.5"
                  onClick={(e) => e.stopPropagation()}
                >
                  <button
                    type="button"
                    title="Bring forward"
                    onClick={() => onReorder(el.id, "forward")}
                    className="rounded p-0.5 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                  >
                    <ArrowUp className="h-3 w-3" />
                  </button>
                  <button
                    type="button"
                    title="Send backward"
                    onClick={() => onReorder(el.id, "backward")}
                    className="rounded p-0.5 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                  >
                    <ArrowDown className="h-3 w-3" />
                  </button>
                  <button
                    type="button"
                    title={isHidden ? "Show" : "Hide"}
                    onClick={() => onToggleVisible(el.id)}
                    className="rounded p-0.5 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                  >
                    {isHidden ? <EyeOff className="h-3 w-3" /> : <Eye className="h-3 w-3" />}
                  </button>
                  <button
                    type="button"
                    title={el.locked ? "Unlock" : "Lock"}
                    onClick={() => onToggleLock(el.id)}
                    className={`rounded p-0.5 hover:bg-slate-200/70 ${
                      el.locked ? "text-amber-600" : "text-slate-400 hover:text-slate-700"
                    }`}
                  >
                    {el.locked ? <Lock className="h-3 w-3" /> : <Unlock className="h-3 w-3" />}
                  </button>
                  <button
                    type="button"
                    title="Delete"
                    onClick={() => onDelete(el.id)}
                    className="rounded p-0.5 text-slate-400 hover:bg-rose-100 hover:text-rose-600"
                  >
                    <Trash2 className="h-3 w-3" />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
