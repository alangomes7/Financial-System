"use client";

import React, { useRef } from "react";
import { RotateCcw, Trash2, Upload } from "lucide-react";
import type { PdfAssetResponse, PdfCanvasElement, PdfObjectFit } from "@/types/api";

interface PdfImageEditorProps {
  element: PdfCanvasElement;
  logoUrl: string | null;
  assets: PdfAssetResponse[];
  assetUrls: Record<string, string>;
  uploadingAsset: boolean;
  onChange: (patch: Partial<PdfCanvasElement>) => void;
  onUploadAsset: (file: File) => Promise<PdfAssetResponse | null>;
  onDeleteAsset: (assetId: string) => Promise<void>;
}

export function PdfImageEditor({
  element,
  logoUrl,
  assets,
  assetUrls,
  uploadingAsset,
  onChange,
  onUploadAsset,
  onDeleteAsset,
}: PdfImageEditorProps) {
  const fileRef = useRef<HTMLInputElement | null>(null);
  const isLogo = element.type === "LOGO";

  const handleFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    const uploaded = await onUploadAsset(file);
    if (uploaded) {
      onChange({ type: "IMAGE", assetId: uploaded.id, name: uploaded.fileName });
    }
  };

  return (
    <div className="space-y-3 text-xs">
      {isLogo ? (
        <div className="rounded-lg border border-indigo-100 bg-indigo-50/60 p-2.5 text-[11px] text-indigo-800">
          This element dynamically renders the company&apos;s uploaded logo from Company Profile.
          {!logoUrl && <p className="mt-1 font-semibold">No logo uploaded yet.</p>}
        </div>
      ) : (
        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <span className="font-semibold text-slate-700">Image Asset</span>
            <button
              type="button"
              disabled={uploadingAsset}
              onClick={() => fileRef.current?.click()}
              className="inline-flex items-center gap-1 rounded-md bg-indigo-600 px-2 py-1 text-[10px] font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              <Upload className="h-3 w-3" />
              <span>{uploadingAsset ? "Uploading..." : "Upload / Replace"}</span>
            </button>
          </div>
          <input
            ref={fileRef}
            type="file"
            accept="image/png,image/jpeg,image/svg+xml,.png,.jpg,.jpeg,.svg"
            onChange={(e) => void handleFile(e)}
            className="hidden"
          />

          {assets.length > 0 && (
            <div className="grid max-h-32 grid-cols-3 gap-1.5 overflow-y-auto rounded-lg border border-slate-200 bg-slate-50 p-1.5">
              {assets.map((asset) => {
                const selected = element.assetId === asset.id;
                const url = assetUrls[asset.id];
                return (
                  <div
                    key={asset.id}
                    className={`group relative flex h-14 cursor-pointer items-center justify-center overflow-hidden rounded border bg-white p-1 ${
                      selected ? "border-indigo-500 ring-2 ring-indigo-200" : "border-slate-200"
                    }`}
                    onClick={() => onChange({ assetId: asset.id, name: asset.fileName })}
                  >
                    {url ? (
                      /* eslint-disable-next-line @next/next/no-img-element */
                      <img src={url} alt={asset.fileName} className="max-h-full max-w-full object-contain" />
                    ) : (
                      <span className="truncate text-[9px] text-slate-400">{asset.fileName}</span>
                    )}
                    <button
                      type="button"
                      title="Delete asset"
                      onClick={(e) => {
                        e.stopPropagation();
                        void onDeleteAsset(asset.id);
                      }}
                      className="absolute right-0.5 top-0.5 hidden rounded bg-rose-600 p-0.5 text-white group-hover:block"
                    >
                      <Trash2 className="h-2.5 w-2.5" />
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Fit & aspect ratio */}
      <div className="grid grid-cols-2 gap-2">
        <label className="space-y-1">
          <span className="text-[11px] font-medium text-slate-600">Object Fit</span>
          <select
            value={element.objectFit || "CONTAIN"}
            onChange={(e) => onChange({ objectFit: e.target.value as PdfObjectFit })}
            className="w-full rounded-lg border border-slate-300 bg-white px-2 py-1 text-[11px]"
          >
            <option value="CONTAIN">Contain (Fit)</option>
            <option value="COVER">Cover (Fill crop)</option>
            <option value="FILL">Stretch</option>
          </select>
        </label>
        <label className="flex items-center gap-1.5 pt-4 text-[11px] font-medium text-slate-700">
          <input
            type="checkbox"
            checked={element.preserveAspectRatio !== false}
            onChange={(e) => onChange({ preserveAspectRatio: e.target.checked })}
          />
          <span>Lock Ratio</span>
        </label>
      </div>

      {/* Crop controls */}
      <div className="space-y-1.5 border-t border-slate-100 pt-2">
        <div className="flex items-center justify-between">
          <span className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">
            Crop (0–100%)
          </span>
          <button
            type="button"
            onClick={() => onChange({ cropX: 0, cropY: 0, cropWidth: 1, cropHeight: 1 })}
            className="inline-flex items-center gap-0.5 text-[10px] text-indigo-600 hover:underline"
          >
            <RotateCcw className="h-2.5 w-2.5" />
            Reset
          </button>
        </div>
        <div className="grid grid-cols-2 gap-2">
          <label className="space-y-0.5">
            <span className="text-[10px] text-slate-500">Left {Math.round((element.cropX ?? 0) * 100)}%</span>
            <input
              type="range"
              min={0}
              max={0.8}
              step={0.02}
              value={element.cropX ?? 0}
              onChange={(e) => {
                const cx = Number(e.target.value);
                const cw = Math.min(element.cropWidth ?? 1, 1 - cx);
                onChange({ cropX: cx, cropWidth: Math.max(0.05, cw) });
              }}
              className="w-full"
            />
          </label>
          <label className="space-y-0.5">
            <span className="text-[10px] text-slate-500">Top {Math.round((element.cropY ?? 0) * 100)}%</span>
            <input
              type="range"
              min={0}
              max={0.8}
              step={0.02}
              value={element.cropY ?? 0}
              onChange={(e) => {
                const cy = Number(e.target.value);
                const ch = Math.min(element.cropHeight ?? 1, 1 - cy);
                onChange({ cropY: cy, cropHeight: Math.max(0.05, ch) });
              }}
              className="w-full"
            />
          </label>
          <label className="space-y-0.5">
            <span className="text-[10px] text-slate-500">Width {Math.round((element.cropWidth ?? 1) * 100)}%</span>
            <input
              type="range"
              min={0.1}
              max={Math.max(0.1, 1 - (element.cropX ?? 0))}
              step={0.02}
              value={element.cropWidth ?? 1}
              onChange={(e) => onChange({ cropWidth: Number(e.target.value) })}
              className="w-full"
            />
          </label>
          <label className="space-y-0.5">
            <span className="text-[10px] text-slate-500">Height {Math.round((element.cropHeight ?? 1) * 100)}%</span>
            <input
              type="range"
              min={0.1}
              max={Math.max(0.1, 1 - (element.cropY ?? 0))}
              step={0.02}
              value={element.cropHeight ?? 1}
              onChange={(e) => onChange({ cropHeight: Number(e.target.value) })}
              className="w-full"
            />
          </label>
        </div>
      </div>

      {/* Border & radius */}
      <div className="grid grid-cols-3 gap-2 border-t border-slate-100 pt-2">
        <label className="space-y-1">
          <span className="text-[10px] text-slate-500">Border</span>
          <input
            type="color"
            value={element.borderColor || "#CBD5E1"}
            onChange={(e) => onChange({ borderColor: e.target.value.toUpperCase() })}
            className="h-7 w-full cursor-pointer rounded border border-slate-300"
          />
        </label>
        <label className="space-y-1">
          <span className="text-[10px] text-slate-500">Border W</span>
          <input
            type="number"
            min={0}
            max={16}
            step={0.5}
            value={element.borderWidth ?? 0}
            onChange={(e) => onChange({ borderWidth: Number(e.target.value) || 0 })}
            className="w-full rounded border border-slate-300 px-1.5 py-1 text-[11px]"
          />
        </label>
        <label className="space-y-1">
          <span className="text-[10px] text-slate-500">Radius</span>
          <input
            type="number"
            min={0}
            max={100}
            value={element.borderRadius ?? 0}
            onChange={(e) => onChange({ borderRadius: Number(e.target.value) || 0 })}
            className="w-full rounded border border-slate-300 px-1.5 py-1 text-[11px]"
          />
        </label>
      </div>
    </div>
  );
}
