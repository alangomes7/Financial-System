"use client";

import React, { useRef, useState } from "react";
import { RotateCw } from "lucide-react";
import type {
  CompanyResponse,
  PdfCanvasElement,
  PdfDesignDocument,
  PdfPageOrientation,
  PdfPageSize,
} from "@/types/api";
import {
  clampElementToBounds,
  computeSmartGuides,
  DEFAULT_MARGIN_H,
  DEFAULT_MARGIN_V,
  getPageDimensions,
  PT_TO_PX,
  roundPt,
  type SmartGuide,
} from "./canvas-engine";
import { PdfCanvasElementRenderer } from "./PdfCanvasElementRenderer";

type HandleId = "nw" | "n" | "ne" | "e" | "se" | "s" | "sw" | "w";

interface InteractionState {
  kind: "drag" | "resize" | "rotate" | "marquee" | "regionHeight";
  region: "header" | "footer";
  startClientX: number;
  startClientY: number;
  handle?: HandleId;
  activeId?: string;
  initialElements: Record<string, PdfCanvasElement>;
  initialHeight?: number;
  centerClientX?: number;
  centerClientY?: number;
  marqueeStart?: { x: number; y: number };
  hasMoved: boolean;
}

interface PdfEditorCanvasProps {
  pageSize: PdfPageSize;
  pageOrientation: PdfPageOrientation;
  headerEnabled: boolean;
  footerEnabled: boolean;
  headerDesign: PdfDesignDocument;
  footerDesign: PdfDesignDocument;
  activeRegion: "header" | "footer";
  selectedIds: string[];
  zoom: number;
  showRulers: boolean;
  showGrid: boolean;
  snapEnabled: boolean;
  company: CompanyResponse | null;
  logoUrl: string | null;
  assetUrls: Record<string, string>;
  onSelectRegion: (region: "header" | "footer") => void;
  onSelectIds: (ids: string[]) => void;
  onLiveElementsChange: (region: "header" | "footer", elements: PdfCanvasElement[], commit: boolean) => void;
  onLiveHeightChange: (region: "header" | "footer", height: number, commit: boolean) => void;
}

const HANDLE_CURSORS: Record<HandleId, string> = {
  nw: "nwse-resize",
  n: "ns-resize",
  ne: "nesw-resize",
  e: "ew-resize",
  se: "nwse-resize",
  s: "ns-resize",
  sw: "nesw-resize",
  w: "ew-resize",
};

const HANDLES: Array<{ id: HandleId; style: React.CSSProperties }> = [
  { id: "nw", style: { left: -4, top: -4 } },
  { id: "n", style: { left: "50%", top: -4, transform: "translateX(-50%)" } },
  { id: "ne", style: { right: -4, top: -4 } },
  { id: "e", style: { right: -4, top: "50%", transform: "translateY(-50%)" } },
  { id: "se", style: { right: -4, bottom: -4 } },
  { id: "s", style: { left: "50%", bottom: -4, transform: "translateX(-50%)" } },
  { id: "sw", style: { left: -4, bottom: -4 } },
  { id: "w", style: { left: -4, top: "50%", transform: "translateY(-50%)" } },
];

export function PdfEditorCanvas({
  pageSize,
  pageOrientation,
  headerEnabled,
  footerEnabled,
  headerDesign,
  footerDesign,
  activeRegion,
  selectedIds,
  zoom,
  showRulers,
  showGrid,
  snapEnabled,
  company,
  logoUrl,
  assetUrls,
  onSelectRegion,
  onSelectIds,
  onLiveElementsChange,
  onLiveHeightChange,
}: PdfEditorCanvasProps) {
  const scale = zoom * PT_TO_PX;
  const pageDims = getPageDimensions(pageSize, pageOrientation);
  const marginLeft = headerDesign.marginLeft ?? DEFAULT_MARGIN_H;
  const marginRight = headerDesign.marginRight ?? DEFAULT_MARGIN_H;
  const marginTop = headerDesign.marginTop ?? DEFAULT_MARGIN_V;
  const marginBottom = footerDesign.marginBottom ?? DEFAULT_MARGIN_V;

  const pageWidthPx = pageDims.width * scale;
  const printableWidthPt = Math.max(200, pageDims.width - marginLeft - marginRight);
  const printableWidthPx = printableWidthPt * scale;

  const headerRef = useRef<HTMLDivElement | null>(null);
  const footerRef = useRef<HTMLDivElement | null>(null);
  const interactionRef = useRef<InteractionState | null>(null);

  const [guides, setGuides] = useState<SmartGuide[]>([]);
  const [marqueeRect, setMarqueeRect] = useState<{
    region: "header" | "footer";
    x: number;
    y: number;
    w: number;
    h: number;
  } | null>(null);
  const [editingTextId, setEditingTextId] = useState<string | null>(null);
  const [rotateAngleTooltip, setRotateAngleTooltip] = useState<number | null>(null);

  const getRegionDoc = (region: "header" | "footer") =>
    region === "header" ? headerDesign : footerDesign;

  const getRegionEl = (region: "header" | "footer") =>
    region === "header" ? headerRef.current : footerRef.current;

  const expandGroupSelection = (elements: PdfCanvasElement[], baseIds: string[]): string[] => {
    const groups = new Set(
      elements
        .filter((e) => baseIds.includes(e.id) && e.groupId)
        .map((e) => e.groupId as string)
    );
    if (groups.size === 0) return baseIds;
    return elements.filter((e) => baseIds.includes(e.id) || (e.groupId && groups.has(e.groupId))).map((e) => e.id);
  };

  const attachGlobalPointerListeners = () => {
    const onMove = (ev: PointerEvent) => {
      const state = interactionRef.current;
      if (!state) return;
      const doc = getRegionDoc(state.region);
      const regionW = doc.width || printableWidthPt;
      const regionH = doc.height || 92;
      const dxPt = (ev.clientX - state.startClientX) / scale;
      const dyPt = (ev.clientY - state.startClientY) / scale;

      if (Math.abs(dxPt) > 0.25 || Math.abs(dyPt) > 0.25) {
        state.hasMoved = true;
      }

      if (state.kind === "regionHeight") {
        const delta = state.region === "header" ? dyPt : -dyPt;
        const nextH = roundPt(Math.max(24, Math.min(320, (state.initialHeight ?? 92) + delta)));
        onLiveHeightChange(state.region, nextH, false);
        return;
      }

      if (state.kind === "marquee" && state.marqueeStart) {
        const container = getRegionEl(state.region);
        if (!container) return;
        const rect = container.getBoundingClientRect();
        const curX = Math.max(0, Math.min(regionW, (ev.clientX - rect.left) / scale));
        const curY = Math.max(0, Math.min(regionH, (ev.clientY - rect.top) / scale));
        setMarqueeRect({
          region: state.region,
          x: Math.min(state.marqueeStart.x, curX),
          y: Math.min(state.marqueeStart.y, curY),
          w: Math.abs(curX - state.marqueeStart.x),
          h: Math.abs(curY - state.marqueeStart.y),
        });
        return;
      }

      if (state.kind === "drag") {
        const movingIds = Object.keys(state.initialElements);
        const movingInitial = movingIds.map((id) => state.initialElements[id]);
        if (movingInitial.length === 0) return;

        // Compute bounding box of moving selection
        const minX = Math.min(...movingInitial.map((e) => e.x));
        const minY = Math.min(...movingInitial.map((e) => e.y));
        const maxX = Math.max(...movingInitial.map((e) => e.x + e.width));
        const maxY = Math.max(...movingInitial.map((e) => e.y + e.height));
        const boxW = maxX - minX;
        const boxH = maxY - minY;

        let targetDx = dxPt;
        let targetDy = dyPt;
        let activeGuides: SmartGuide[] = [];

        if (snapEnabled) {
          const siblings = (doc.elements ?? [])
            .filter((e) => !movingIds.includes(e.id) && e.visible !== false)
            .map((e) => ({ x: e.x, y: e.y, width: e.width, height: e.height }));
          const snapped = computeSmartGuides(
            { x: minX + dxPt, y: minY + dyPt, width: boxW, height: boxH },
            siblings,
            regionW,
            regionH,
            4
          );
          targetDx = snapped.snappedX - minX;
          targetDy = snapped.snappedY - minY;
          activeGuides = snapped.guides;
        }

        // Clamp whole selection inside canvas
        targetDx = Math.max(-minX, Math.min(regionW - maxX, targetDx));
        targetDy = Math.max(-minY, Math.min(regionH - maxY, targetDy));

        setGuides(activeGuides);
        const nextElements = (doc.elements ?? []).map((el) => {
          const init = state.initialElements[el.id];
          if (!init) return el;
          return {
            ...el,
            x: roundPt(init.x + targetDx),
            y: roundPt(init.y + targetDy),
          };
        });
        onLiveElementsChange(state.region, nextElements, false);
        return;
      }

      if (state.kind === "resize" && state.activeId && state.handle) {
        const init = state.initialElements[state.activeId];
        if (!init) return;
        let { x, y, width, height } = init;
        const h = state.handle;
        const keepRatio =
          ev.shiftKey ||
          ((init.type === "LOGO" || init.type === "IMAGE") && init.preserveAspectRatio !== false);
        const ratio = init.height > 0 ? init.width / init.height : 1;

        if (h.includes("e")) width = init.width + dxPt;
        if (h.includes("w")) {
          x = init.x + dxPt;
          width = init.width - dxPt;
        }
        if (h.includes("s")) height = init.height + dyPt;
        if (h.includes("n")) {
          y = init.y + dyPt;
          height = init.height - dyPt;
        }

        if (width < 6) {
          if (h.includes("w")) x = init.x + init.width - 6;
          width = 6;
        }
        if (height < 3) {
          if (h.includes("n")) y = init.y + init.height - 3;
          height = 3;
        }

        if (keepRatio && ratio > 0) {
          if (h === "e" || h === "w") {
            height = width / ratio;
          } else if (h === "n" || h === "s") {
            width = height * ratio;
          } else {
            const candidateH = width / ratio;
            height = Math.max(3, candidateH);
            if (h.includes("n")) y = init.y + init.height - height;
          }
        }

        const clamped = clampElementToBounds({ ...init, x, y, width, height }, regionW, regionH);
        const nextElements = (doc.elements ?? []).map((el) =>
          el.id === state.activeId ? clamped : el
        );
        onLiveElementsChange(state.region, nextElements, false);
        return;
      }

      if (state.kind === "rotate" && state.activeId && state.centerClientX != null && state.centerClientY != null) {
        const rad = Math.atan2(ev.clientY - state.centerClientY, ev.clientX - state.centerClientX);
        let deg = (rad * 180) / Math.PI + 90;
        if (ev.shiftKey) {
          deg = Math.round(deg / 15) * 15;
        }
        deg = Math.round(((deg + 180) % 360) - 180);
        setRotateAngleTooltip(deg);
        const nextElements = (doc.elements ?? []).map((el) =>
          el.id === state.activeId ? { ...el, rotation: deg } : el
        );
        onLiveElementsChange(state.region, nextElements, false);
      }
    };

    const onUp = () => {
      const state = interactionRef.current;
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      interactionRef.current = null;
      setGuides([]);
      setRotateAngleTooltip(null);

      if (!state) return;

      if (state.kind === "marquee") {
        setMarqueeRect((prev) => {
          if (prev && prev.region === state.region && (prev.w > 2 || prev.h > 2)) {
            const doc = getRegionDoc(state.region);
            const hits = (doc.elements ?? [])
              .filter(
                (e) =>
                  e.visible !== false &&
                  e.x < prev.x + prev.w &&
                  e.x + e.width > prev.x &&
                  e.y < prev.y + prev.h &&
                  e.y + e.height > prev.y
              )
              .map((e) => e.id);
            onSelectIds(expandGroupSelection(doc.elements ?? [], hits));
          }
          return null;
        });
        return;
      }

      if (state.hasMoved) {
        const doc = getRegionDoc(state.region);
        if (state.kind === "regionHeight") {
          onLiveHeightChange(state.region, doc.height, true);
        } else {
          onLiveElementsChange(state.region, doc.elements ?? [], true);
        }
      }
    };

    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  };

  const handleElementPointerDown = (
    e: React.PointerEvent,
    region: "header" | "footer",
    el: PdfCanvasElement
  ) => {
    if (editingTextId === el.id) return;
    e.stopPropagation();
    const doc = getRegionDoc(region);
    const elements = doc.elements ?? [];

    if (region !== activeRegion) {
      onSelectRegion(region);
    }

    let nextSelected: string[];
    if (e.shiftKey) {
      nextSelected = selectedIds.includes(el.id)
        ? selectedIds.filter((id) => id !== el.id)
        : expandGroupSelection(elements, [...selectedIds, el.id]);
    } else if (selectedIds.includes(el.id) && region === activeRegion) {
      nextSelected = selectedIds;
    } else {
      nextSelected = expandGroupSelection(elements, [el.id]);
    }
    onSelectIds(nextSelected);

    if (el.locked) return;

    const initialElements: Record<string, PdfCanvasElement> = {};
    elements
      .filter((item) => nextSelected.includes(item.id) && !item.locked)
      .forEach((item) => {
        initialElements[item.id] = { ...item };
      });

    interactionRef.current = {
      kind: "drag",
      region,
      startClientX: e.clientX,
      startClientY: e.clientY,
      initialElements,
      hasMoved: false,
    };
    attachGlobalPointerListeners();
  };

  const handleResizePointerDown = (
    e: React.PointerEvent,
    region: "header" | "footer",
    el: PdfCanvasElement,
    handle: HandleId
  ) => {
    e.stopPropagation();
    if (el.locked) return;
    interactionRef.current = {
      kind: "resize",
      region,
      startClientX: e.clientX,
      startClientY: e.clientY,
      handle,
      activeId: el.id,
      initialElements: { [el.id]: { ...el } },
      hasMoved: false,
    };
    attachGlobalPointerListeners();
  };

  const handleRotatePointerDown = (
    e: React.PointerEvent,
    region: "header" | "footer",
    el: PdfCanvasElement
  ) => {
    e.stopPropagation();
    if (el.locked) return;
    const container = getRegionEl(region);
    if (!container) return;
    const rect = container.getBoundingClientRect();
    interactionRef.current = {
      kind: "rotate",
      region,
      startClientX: e.clientX,
      startClientY: e.clientY,
      activeId: el.id,
      initialElements: { [el.id]: { ...el } },
      centerClientX: rect.left + (el.x + el.width / 2) * scale,
      centerClientY: rect.top + (el.y + el.height / 2) * scale,
      hasMoved: false,
    };
    attachGlobalPointerListeners();
  };

  const handleCanvasBgPointerDown = (e: React.PointerEvent, region: "header" | "footer") => {
    e.stopPropagation();
    setEditingTextId(null);
    onSelectRegion(region);
    onSelectIds([]);
    const container = getRegionEl(region);
    if (!container) return;
    const rect = container.getBoundingClientRect();
    const startX = (e.clientX - rect.left) / scale;
    const startY = (e.clientY - rect.top) / scale;
    interactionRef.current = {
      kind: "marquee",
      region,
      startClientX: e.clientX,
      startClientY: e.clientY,
      initialElements: {},
      marqueeStart: { x: startX, y: startY },
      hasMoved: false,
    };
    attachGlobalPointerListeners();
  };

  const renderRegion = (region: "header" | "footer") => {
    const doc = getRegionDoc(region);
    const enabled = region === "header" ? headerEnabled : footerEnabled;
    const isActive = activeRegion === region;
    const regionH = doc.height || (region === "header" ? 92 : 32);
    const heightPx = regionH * scale;
    const sorted = [...(doc.elements ?? [])].sort((a, b) => (a.zIndex ?? 0) - (b.zIndex ?? 0));
    const singleSelectedId = isActive && selectedIds.length === 1 ? selectedIds[0] : null;
    const gridPx = Math.max(4, (doc.gridSize || 4) * scale);

    return (
      <div className="space-y-1">
        <div className="flex items-center justify-between text-[10px] font-bold uppercase tracking-wide">
          <button
            type="button"
            onClick={() => {
              onSelectRegion(region);
              onSelectIds([]);
            }}
            className={`rounded px-1.5 py-0.5 ${
              isActive ? "bg-indigo-600 text-white" : "bg-slate-200 text-slate-600 hover:bg-slate-300"
            }`}
          >
            {region === "header" ? "Header Canvas" : "Footer Canvas"} ({Math.round(doc.width)} × {Math.round(regionH)} pt)
          </button>
          {!enabled && <span className="text-amber-600">Disabled on PDF</span>}
        </div>

        <div className="relative flex">
          {/* Vertical Ruler */}
          {showRulers && (
            <div
              className="relative mr-1 w-5 shrink-0 select-none overflow-hidden border-r border-slate-300 bg-slate-50 text-[8px] text-slate-400"
              style={{ height: `${heightPx}px` }}
            >
              {Array.from({ length: Math.ceil(regionH / 20) + 1 }).map((_, idx) => {
                const pt = idx * 20;
                if (pt > regionH) return null;
                return (
                  <div
                    key={pt}
                    className="absolute right-0 flex items-center"
                    style={{ top: `${pt * scale}px` }}
                  >
                    <span className="mr-0.5 leading-none">{pt}</span>
                    <span className="block h-px w-1 bg-slate-400" />
                  </div>
                );
              })}
            </div>
          )}

          {/* Region Editable Surface */}
          <div
            ref={region === "header" ? headerRef : footerRef}
            onPointerDown={(e) => handleCanvasBgPointerDown(e, region)}
            className={`relative select-none overflow-visible transition ${
              isActive ? "ring-2 ring-indigo-500/80" : "ring-1 ring-slate-300 hover:ring-indigo-300"
            } ${!enabled ? "opacity-45" : ""}`}
            style={{
              width: `${printableWidthPx}px`,
              height: `${heightPx}px`,
              backgroundColor: doc.backgroundColor || "#FFFFFF",
              backgroundImage: showGrid
                ? `linear-gradient(to right, rgba(99,102,241,0.14) 1px, transparent 1px), linear-gradient(to bottom, rgba(99,102,241,0.14) 1px, transparent 1px)`
                : undefined,
              backgroundSize: showGrid ? `${gridPx}px ${gridPx}px` : undefined,
              borderTop:
                (doc.borderTopWidth ?? 0) > 0
                  ? `${(doc.borderTopWidth ?? 0) * scale}px solid ${doc.borderTopColor || "#CBD5E1"}`
                  : undefined,
              borderBottom:
                (doc.borderBottomWidth ?? 0) > 0
                  ? `${(doc.borderBottomWidth ?? 0) * scale}px solid ${doc.borderBottomColor || "#4F46E5"}`
                  : undefined,
            }}
          >
            {/* Elements */}
            {sorted.map((el) => {
              if (el.visible === false) return null;
              const isSelected = isActive && selectedIds.includes(el.id);
              const isSingle = el.id === singleSelectedId;
              const isEditing = editingTextId === el.id;

              return (
                <div
                  key={el.id}
                  onPointerDown={(e) => handleElementPointerDown(e, region, el)}
                  onDoubleClick={(e) => {
                    if (el.type === "TEXT" && !el.locked) {
                      e.stopPropagation();
                      setEditingTextId(el.id);
                    }
                  }}
                  style={{
                    position: "absolute",
                    left: `${el.x * scale}px`,
                    top: `${el.y * scale}px`,
                    width: `${el.width * scale}px`,
                    height: `${el.height * scale}px`,
                    transform: el.rotation ? `rotate(${el.rotation}deg)` : undefined,
                    transformOrigin: "center center",
                    cursor: el.locked ? "not-allowed" : isEditing ? "text" : "move",
                    zIndex: el.zIndex ?? 1,
                  }}
                  className={
                    isSelected
                      ? "outline outline-[1.5px] outline-indigo-500"
                      : "hover:outline hover:outline-1 hover:outline-dashed hover:outline-indigo-400/70"
                  }
                >
                  <PdfCanvasElementRenderer
                    element={el}
                    scale={scale}
                    mode="edit"
                    company={company}
                    logoUrl={logoUrl}
                    assetUrls={assetUrls}
                    isEditingText={isEditing}
                    onTextChange={(nextContent) => {
                      const nextElements = (doc.elements ?? []).map((item) =>
                        item.id === el.id ? { ...item, content: nextContent } : item
                      );
                      onLiveElementsChange(region, nextElements, false);
                    }}
                    onTextBlur={() => {
                      setEditingTextId(null);
                      onLiveElementsChange(region, doc.elements ?? [], true);
                    }}
                  />

                  {/* Resize & Rotate Handles for Single Selection */}
                  {isSingle && !el.locked && !isEditing && (
                    <>
                      {HANDLES.map((h) => (
                        <div
                          key={h.id}
                          onPointerDown={(e) => handleResizePointerDown(e, region, el, h.id)}
                          style={{
                            ...h.style,
                            cursor: HANDLE_CURSORS[h.id],
                          }}
                          className="absolute h-2 w-2 rounded-[2px] border border-indigo-600 bg-white shadow-xs"
                        />
                      ))}
                      <button
                        type="button"
                        onPointerDown={(e) => handleRotatePointerDown(e, region, el)}
                        title="Drag to rotate (Shift = 15° snap)"
                        className="absolute -top-6 left-1/2 flex h-4 w-4 -translate-x-1/2 cursor-grab items-center justify-center rounded-full border border-indigo-600 bg-white text-indigo-600 shadow-xs"
                      >
                        <RotateCw className="h-2.5 w-2.5" />
                      </button>
                      {rotateAngleTooltip !== null && (
                        <div className="pointer-events-none absolute -top-11 left-1/2 -translate-x-1/2 rounded bg-slate-900 px-1.5 py-0.5 text-[9px] font-bold text-white">
                          {rotateAngleTooltip}°
                        </div>
                      )}
                    </>
                  )}
                </div>
              );
            })}

            {/* Smart Alignment Guides */}
            {isActive &&
              guides.map((g, idx) =>
                g.axis === "x" ? (
                  <div
                    key={idx}
                    className="pointer-events-none absolute bottom-0 top-0 w-px bg-rose-500"
                    style={{ left: `${g.position * scale}px`, zIndex: 999 }}
                  />
                ) : (
                  <div
                    key={idx}
                    className="pointer-events-none absolute left-0 right-0 h-px bg-rose-500"
                    style={{ top: `${g.position * scale}px`, zIndex: 999 }}
                  />
                )
              )}

            {/* Rubber-band Marquee Selection */}
            {marqueeRect && marqueeRect.region === region && (
              <div
                className="pointer-events-none absolute border border-indigo-500 bg-indigo-500/15"
                style={{
                  left: `${marqueeRect.x * scale}px`,
                  top: `${marqueeRect.y * scale}px`,
                  width: `${marqueeRect.w * scale}px`,
                  height: `${marqueeRect.h * scale}px`,
                  zIndex: 998,
                }}
              />
            )}

            {/* Region height drag bar */}
            <div
              onPointerDown={(e) => {
                e.stopPropagation();
                onSelectRegion(region);
                interactionRef.current = {
                  kind: "regionHeight",
                  region,
                  startClientX: e.clientX,
                  startClientY: e.clientY,
                  initialElements: {},
                  initialHeight: regionH,
                  hasMoved: false,
                };
                attachGlobalPointerListeners();
              }}
              title={`Drag to resize ${region} height`}
              className={`absolute left-0 right-0 flex h-2.5 cursor-ns-resize items-center justify-center opacity-0 hover:opacity-100 ${
                region === "header" ? "-bottom-1.5" : "-top-1.5"
              }`}
            >
              <div className="h-1 w-12 rounded-full bg-indigo-500" />
            </div>
          </div>
        </div>
      </div>
    );
  };

  return (
    <div className="overflow-auto rounded-xl border border-slate-200 bg-slate-200/75 p-4">
      {/* Document Sheet Container representing real page dimensions + margins */}
      <div
        className="mx-auto bg-white shadow-md"
        style={{
          width: `${pageWidthPx + (showRulers ? 24 : 0)}px`,
          paddingTop: `${marginTop * scale}px`,
          paddingBottom: `${marginBottom * scale}px`,
          paddingLeft: `${Math.max(4, marginLeft * scale - (showRulers ? 24 : 0))}px`,
          paddingRight: `${marginRight * scale}px`,
          boxSizing: "border-box",
        }}
      >
        {/* Horizontal Ruler */}
        {showRulers && (
          <div
            className="relative mb-1 ml-6 h-4 select-none overflow-hidden border-b border-slate-300 bg-slate-50 text-[8px] text-slate-400"
            style={{ width: `${printableWidthPx}px` }}
          >
            {Array.from({ length: Math.ceil(printableWidthPt / 40) + 1 }).map((_, idx) => {
              const pt = idx * 40;
              if (pt > printableWidthPt) return null;
              return (
                <div
                  key={pt}
                  className="absolute bottom-0 flex flex-col items-center"
                  style={{ left: `${pt * scale}px` }}
                >
                  <span className="leading-none">{pt}</span>
                  <span className="block h-1 w-px bg-slate-400" />
                </div>
              );
            })}
          </div>
        )}

        {/* Header Canvas */}
        {renderRegion("header")}

        {/* Sample Non-Editable Body Indicator */}
        <div
          className="my-5 rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-4 py-5"
          style={{ marginLeft: showRulers ? "24px" : 0 }}
        >
          <p className="text-[10px] font-bold uppercase tracking-wider text-slate-400">
            Document Body Area ({pageSize} · {pageOrientation}) — Margins {marginTop}/{marginRight}/{marginBottom}/{marginLeft} pt
          </p>
          <div className="mt-2.5 space-y-1.5">
            <div className="h-2 w-1/3 rounded bg-slate-200" />
            <div className="h-1.5 w-full rounded bg-slate-200/70" />
            <div className="h-1.5 w-5/6 rounded bg-slate-200/70" />
            <div className="h-1.5 w-2/3 rounded bg-slate-200/70" />
          </div>
        </div>

        {/* Footer Canvas */}
        {renderRegion("footer")}
      </div>
    </div>
  );
}
