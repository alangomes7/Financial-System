"use client";

import React from "react";
import {
  AlignCenterHorizontal,
  AlignCenterVertical,
  AlignEndHorizontal,
  AlignEndVertical,
  AlignHorizontalDistributeCenter,
  AlignStartHorizontal,
  AlignStartVertical,
  AlignVerticalDistributeCenter,
  Copy,
  Group,
  Lock,
  Trash2,
  Ungroup,
  Unlock,
} from "lucide-react";
import type {
  PdfAssetResponse,
  PdfCanvasElement,
  PdfDesignDocument,
  PdfPageOrientation,
  PdfPageSize,
} from "@/types/api";
import type { AlignDirection, LayerAction } from "./canvas-engine";
import { PdfImageEditor } from "./PdfImageEditor";
import { PdfLayerManager } from "./PdfLayerManager";
import { PdfPageSettings } from "./PdfPageSettings";
import { PdfShapeEditor } from "./PdfShapeEditor";
import { PdfTextEditor } from "./PdfTextEditor";

interface PdfElementPropertiesPanelProps {
  activeRegion: "header" | "footer";
  activeDoc: PdfDesignDocument;
  pageSize: PdfPageSize;
  pageOrientation: PdfPageOrientation;
  headerEnabled: boolean;
  footerEnabled: boolean;
  selectedIds: string[];
  logoUrl: string | null;
  assets: PdfAssetResponse[];
  assetUrls: Record<string, string>;
  uploadingAsset: boolean;
  onSelect: (ids: string[]) => void;
  onUpdateElement: (id: string, patch: Partial<PdfCanvasElement>) => void;
  onAlign: (dir: AlignDirection) => void;
  onDistribute: (axis: "horizontal" | "vertical") => void;
  onGroup: () => void;
  onUngroup: () => void;
  onDuplicateSelected: () => void;
  onDeleteIds: (ids: string[]) => void;
  onReorderLayer: (id: string, action: LayerAction) => void;
  onToggleLock: (id: string) => void;
  onToggleVisible: (id: string) => void;
  onChangePage: (patch: {
    pageSize?: PdfPageSize;
    pageOrientation?: PdfPageOrientation;
    headerEnabled?: boolean;
    footerEnabled?: boolean;
  }) => void;
  onChangeDoc: (patch: Partial<PdfDesignDocument>) => void;
  onUploadAsset: (file: File) => Promise<PdfAssetResponse | null>;
  onDeleteAsset: (assetId: string) => Promise<void>;
}

export function PdfElementPropertiesPanel({
  activeRegion,
  activeDoc,
  pageSize,
  pageOrientation,
  headerEnabled,
  footerEnabled,
  selectedIds,
  logoUrl,
  assets,
  assetUrls,
  uploadingAsset,
  onSelect,
  onUpdateElement,
  onAlign,
  onDistribute,
  onGroup,
  onUngroup,
  onDuplicateSelected,
  onDeleteIds,
  onReorderLayer,
  onToggleLock,
  onToggleVisible,
  onChangePage,
  onChangeDoc,
  onUploadAsset,
  onDeleteAsset,
}: PdfElementPropertiesPanelProps) {
  const elements = activeDoc.elements ?? [];
  const selectedElements = elements.filter((el) => selectedIds.includes(el.id));
  const single = selectedElements.length === 1 ? selectedElements[0] : null;
  const hasGrouped = selectedElements.some((el) => Boolean(el.groupId));

  return (
    <aside className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-3.5 shadow-xs">
      {single ? (
        <div className="space-y-3">
          <div className="flex items-center justify-between border-b border-slate-100 pb-2">
            <div>
              <p className="text-[10px] font-bold uppercase tracking-wider text-indigo-600">
                {single.type}
              </p>
              <input
                type="text"
                value={single.name ?? ""}
                onChange={(e) => onUpdateElement(single.id, { name: e.target.value })}
                placeholder="Element name"
                className="w-36 border-0 bg-transparent p-0 text-xs font-bold text-slate-900 focus:outline-none"
              />
            </div>
            <div className="flex items-center gap-1">
              <button
                type="button"
                title={single.locked ? "Unlock" : "Lock"}
                onClick={() => onToggleLock(single.id)}
                className={`rounded p-1 hover:bg-slate-100 ${
                  single.locked ? "text-amber-600" : "text-slate-500"
                }`}
              >
                {single.locked ? <Lock className="h-3.5 w-3.5" /> : <Unlock className="h-3.5 w-3.5" />}
              </button>
              <button
                type="button"
                title="Duplicate"
                onClick={onDuplicateSelected}
                className="rounded p-1 text-slate-500 hover:bg-slate-100"
              >
                <Copy className="h-3.5 w-3.5" />
              </button>
              <button
                type="button"
                title="Delete"
                onClick={() => onDeleteIds([single.id])}
                className="rounded p-1 text-rose-500 hover:bg-rose-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>

          {/* Position, Size, Rotation, Opacity */}
          <div className="grid grid-cols-4 gap-1.5 text-[10px]">
            {(
              [
                ["x", "X (pt)"],
                ["y", "Y (pt)"],
                ["width", "W (pt)"],
                ["height", "H (pt)"],
              ] as Array<[keyof PdfCanvasElement, string]>
            ).map(([key, label]) => (
              <label key={key} className="space-y-0.5">
                <span className="text-slate-400">{label}</span>
                <input
                  type="number"
                  step={0.5}
                  value={Math.round(((single[key] as number) ?? 0) * 10) / 10}
                  onChange={(e) => onUpdateElement(single.id, { [key]: Number(e.target.value) || 0 })}
                  className="w-full rounded border border-slate-300 px-1 py-0.5 text-[11px] tabular-nums"
                />
              </label>
            ))}
          </div>

          <div className="grid grid-cols-2 gap-2 text-[10px]">
            <label className="space-y-0.5">
              <span className="text-slate-500">Rotation ({Math.round(single.rotation ?? 0)}°)</span>
              <input
                type="range"
                min={-180}
                max={180}
                step={1}
                value={single.rotation ?? 0}
                onChange={(e) => onUpdateElement(single.id, { rotation: Number(e.target.value) })}
                className="w-full"
              />
            </label>
            <label className="space-y-0.5">
              <span className="text-slate-500">
                Opacity ({Math.round((single.opacity ?? 1) * 100)}%)
              </span>
              <input
                type="range"
                min={0.05}
                max={1}
                step={0.05}
                value={single.opacity ?? 1}
                onChange={(e) => onUpdateElement(single.id, { opacity: Number(e.target.value) })}
                className="w-full"
              />
            </label>
          </div>

          {/* Quick align to canvas */}
          <div className="flex items-center justify-between gap-1 border-y border-slate-100 py-1.5">
            {(
              [
                ["left", AlignStartHorizontal, "Align Left"],
                ["centerX", AlignCenterHorizontal, "Center Horizontally"],
                ["right", AlignEndHorizontal, "Align Right"],
                ["top", AlignStartVertical, "Align Top"],
                ["centerY", AlignCenterVertical, "Center Vertically"],
                ["bottom", AlignEndVertical, "Align Bottom"],
              ] as Array<[AlignDirection, typeof AlignStartHorizontal, string]>
            ).map(([dir, Icon, title]) => (
              <button
                key={dir}
                type="button"
                title={title}
                onClick={() => onAlign(dir)}
                className="rounded p-1 text-slate-600 hover:bg-slate-100"
              >
                <Icon className="h-3.5 w-3.5" />
              </button>
            ))}
          </div>

          {/* Contextual Editor */}
          {single.type === "TEXT" && (
            <PdfTextEditor
              element={single}
              onChange={(patch) => onUpdateElement(single.id, patch)}
            />
          )}
          {(single.type === "LOGO" || single.type === "IMAGE") && (
            <PdfImageEditor
              element={single}
              logoUrl={logoUrl}
              assets={assets}
              assetUrls={assetUrls}
              uploadingAsset={uploadingAsset}
              onChange={(patch) => onUpdateElement(single.id, patch)}
              onUploadAsset={onUploadAsset}
              onDeleteAsset={onDeleteAsset}
            />
          )}
          {(single.type === "RECTANGLE" || single.type === "CIRCLE" || single.type === "LINE") && (
            <PdfShapeEditor
              element={single}
              onChange={(patch) => onUpdateElement(single.id, patch)}
            />
          )}
        </div>
      ) : selectedElements.length > 1 ? (
        <div className="space-y-3 text-xs">
          <div className="flex items-center justify-between border-b border-slate-100 pb-2">
            <span className="font-bold text-slate-900">
              {selectedElements.length} Elements Selected
            </span>
            <button
              type="button"
              onClick={() => onDeleteIds(selectedIds)}
              className="rounded p-1 text-rose-500 hover:bg-rose-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
            </button>
          </div>

          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={onGroup}
              className="inline-flex flex-1 items-center justify-center gap-1 rounded-lg border border-slate-300 bg-white px-2 py-1.5 font-semibold text-slate-700 hover:bg-slate-50"
            >
              <Group className="h-3.5 w-3.5" />
              Group
            </button>
            {hasGrouped && (
              <button
                type="button"
                onClick={onUngroup}
                className="inline-flex flex-1 items-center justify-center gap-1 rounded-lg border border-slate-300 bg-white px-2 py-1.5 font-semibold text-slate-700 hover:bg-slate-50"
              >
                <Ungroup className="h-3.5 w-3.5" />
                Ungroup
              </button>
            )}
          </div>

          <div>
            <p className="mb-1 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
              Align Selection
            </p>
            <div className="grid grid-cols-6 gap-1">
              {(
                [
                  ["left", AlignStartHorizontal, "Left"],
                  ["centerX", AlignCenterHorizontal, "Center X"],
                  ["right", AlignEndHorizontal, "Right"],
                  ["top", AlignStartVertical, "Top"],
                  ["centerY", AlignCenterVertical, "Center Y"],
                  ["bottom", AlignEndVertical, "Bottom"],
                ] as Array<[AlignDirection, typeof AlignStartHorizontal, string]>
              ).map(([dir, Icon, title]) => (
                <button
                  key={dir}
                  type="button"
                  title={title}
                  onClick={() => onAlign(dir)}
                  className="flex items-center justify-center rounded-md border border-slate-200 p-1.5 text-slate-600 hover:bg-slate-50"
                >
                  <Icon className="h-3.5 w-3.5" />
                </button>
              ))}
            </div>
          </div>

          {selectedElements.length >= 3 && (
            <div>
              <p className="mb-1 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
                Distribute Evenly
              </p>
              <div className="grid grid-cols-2 gap-1.5">
                <button
                  type="button"
                  onClick={() => onDistribute("horizontal")}
                  className="inline-flex items-center justify-center gap-1 rounded-md border border-slate-200 px-2 py-1.5 text-[11px] font-medium hover:bg-slate-50"
                >
                  <AlignHorizontalDistributeCenter className="h-3.5 w-3.5" />
                  Horizontal
                </button>
                <button
                  type="button"
                  onClick={() => onDistribute("vertical")}
                  className="inline-flex items-center justify-center gap-1 rounded-md border border-slate-200 px-2 py-1.5 text-[11px] font-medium hover:bg-slate-50"
                >
                  <AlignVerticalDistributeCenter className="h-3.5 w-3.5" />
                  Vertical
                </button>
              </div>
            </div>
          )}
        </div>
      ) : (
        <div className="space-y-2">
          <p className="border-b border-slate-100 pb-1.5 text-[11px] font-bold uppercase tracking-wide text-slate-500">
            Page &amp; {activeRegion === "header" ? "Header" : "Footer"} Setup
          </p>
          <PdfPageSettings
            activeRegion={activeRegion}
            pageSize={pageSize}
            pageOrientation={pageOrientation}
            headerEnabled={headerEnabled}
            footerEnabled={footerEnabled}
            activeDoc={activeDoc}
            onChangePage={onChangePage}
            onChangeDoc={onChangeDoc}
          />
        </div>
      )}

      <div className="border-t border-slate-100 pt-3">
        <PdfLayerManager
          elements={elements}
          selectedIds={selectedIds}
          onSelect={onSelect}
          onToggleLock={onToggleLock}
          onToggleVisible={onToggleVisible}
          onReorder={onReorderLayer}
          onDelete={(id) => onDeleteIds([id])}
        />
      </div>
    </aside>
  );
}
