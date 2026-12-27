"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AlertTriangle } from "lucide-react";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { pdfDesignApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { isValidPdfImageFile, prepareImageFileForUpload } from "@/lib/file-validation";
import { useToast } from "@/lib/toast-context";
import type {
  CompanyPdfSettingsResponse,
  CompanyResponse,
  PdfAssetResponse,
  PdfCanvasElement,
  PdfDesignDocument,
  PdfElementType,
  PdfPageOrientation,
  PdfPageSize,
  UpdateCompanyPdfSettingsRequest,
} from "@/types/api";
import {
  alignElements,
  clampElementToBounds,
  cloneDeep,
  createCanvasElement,
  createDefaultFooterDesign,
  createDefaultHeaderDesign,
  distributeElements,
  duplicateElements,
  getPrintableWidth,
  groupElements,
  reorderLayer,
  uid,
  ungroupElements,
  validateDesign,
  type AlignDirection,
  type LayerAction,
} from "./canvas-engine";
import { PdfEditorCanvas } from "./PdfEditorCanvas";
import { PdfEditorToolbar } from "./PdfEditorToolbar";
import { PdfElementPropertiesPanel } from "./PdfElementPropertiesPanel";
import { PdfLivePreview } from "./PdfLivePreview";

interface PdfDocumentEditorProps {
  company: CompanyResponse | null;
  logoUrl: string | null;
  defaultLogoWidthPt?: number;
  defaultLogoHeightPt?: number;
}

export function PdfDocumentEditor({
  company: propCompany,
  logoUrl,
  defaultLogoWidthPt = 72,
  defaultLogoHeightPt = 50,
}: PdfDocumentEditorProps) {
  const { company: authCompany } = useAuth();
  const company = propCompany ?? authCompany;
  const toast = useToast();
  const [loaded, setLoaded] = useState(false);
  const loading = !loaded;
  const [saving, setSaving] = useState(false);
  const [uploadingAsset, setUploadingAsset] = useState(false);
  const [settings, setSettings] = useState<CompanyPdfSettingsResponse | null>(null);
  const [draft, setDraft] = useState<UpdateCompanyPdfSettingsRequest | null>(null);
  const [assets, setAssets] = useState<PdfAssetResponse[]>([]);
  const [assetUrls, setAssetUrls] = useState<Record<string, string>>({});
  const assetUrlsRef = useRef<Record<string, string>>({});

  const [activeRegion, setActiveRegion] = useState<"header" | "footer">("header");
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [clipboard, setClipboard] = useState<PdfCanvasElement[]>([]);
  const [zoom, setZoom] = useState(1.0);
  const [showRulers, setShowRulers] = useState(true);
  const [showGrid, setShowGrid] = useState(false);
  const [snapEnabled, setSnapEnabled] = useState(true);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [resetConfirmOpen, setResetConfirmOpen] = useState(false);
  const [dirty, setDirty] = useState(false);

  const [past, setPast] = useState<UpdateCompanyPdfSettingsRequest[]>([]);
  const [future, setFuture] = useState<UpdateCompanyPdfSettingsRequest[]>([]);
  const lastCommittedRef = useRef<UpdateCompanyPdfSettingsRequest | null>(null);

  const registerAssetUrl = useCallback((assetId: string, url: string) => {
    setAssetUrls((prev) => {
      const old = prev[assetId];
      if (old && old !== url) URL.revokeObjectURL(old);
      const next = { ...prev, [assetId]: url };
      assetUrlsRef.current = next;
      return next;
    });
  }, []);

  useEffect(() => {
    return () => {
      Object.values(assetUrlsRef.current).forEach((u) => URL.revokeObjectURL(u));
      assetUrlsRef.current = {};
    };
  }, []);

  const loadAssets = useCallback(async () => {
    try {
      const list = await pdfDesignApi.listAssets();
      setAssets(list);
      await Promise.all(
        list.map(async (asset) => {
          if (assetUrlsRef.current[asset.id]) return;
          try {
            const { blob } = await pdfDesignApi.fetchAssetBlob(asset.id);
            registerAssetUrl(asset.id, URL.createObjectURL(blob));
          } catch {
            // ignore broken asset preview
          }
        })
      );
    } catch {
      // ignore if empty or offline
    }
  }, [registerAssetUrl]);

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const res = await pdfDesignApi.get();
        if (!active) return;
        setSettings(res);
        const initialDraft: UpdateCompanyPdfSettingsRequest = {
          pageSize: res.pageSize,
          pageOrientation: res.pageOrientation,
          headerEnabled: res.headerEnabled,
          headerDesign: res.headerDesign,
          footerEnabled: res.footerEnabled,
          footerDesign: res.footerDesign,
        };
        setDraft(initialDraft);
        lastCommittedRef.current = cloneDeep(initialDraft);
        setPast([]);
        setFuture([]);
        setDirty(false);
        await loadAssets();
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : "Failed to load PDF design.");
      } finally {
        if (active) {
          setLoaded(true);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [loadAssets, toast]);

  const pushHistory = useCallback((snapshot: UpdateCompanyPdfSettingsRequest) => {
    setPast((prev) => [...prev.slice(-49), cloneDeep(snapshot)]);
    setFuture([]);
  }, []);

  const commitDraft = useCallback(
    (next: UpdateCompanyPdfSettingsRequest) => {
      if (lastCommittedRef.current) {
        pushHistory(lastCommittedRef.current);
      }
      lastCommittedRef.current = cloneDeep(next);
      setDraft(next);
      setDirty(true);
    },
    [pushHistory]
  );

  const handleUndo = useCallback(() => {
    setPast((prev) => {
      if (prev.length === 0 || !draft) return prev;
      const previous = prev[prev.length - 1];
      setFuture((f) => [cloneDeep(draft), ...f.slice(0, 49)]);
      lastCommittedRef.current = cloneDeep(previous);
      setDraft(previous);
      setDirty(true);
      return prev.slice(0, -1);
    });
  }, [draft]);

  const handleRedo = useCallback(() => {
    setFuture((prev) => {
      if (prev.length === 0 || !draft) return prev;
      const next = prev[0];
      setPast((p) => [...p.slice(-49), cloneDeep(draft)]);
      lastCommittedRef.current = cloneDeep(next);
      setDraft(next);
      setDirty(true);
      return prev.slice(1);
    });
  }, [draft]);

  const activeDoc: PdfDesignDocument = useMemo(() => {
    if (!draft) return createDefaultHeaderDesign();
    return (
      (activeRegion === "header" ? draft.headerDesign : draft.footerDesign) ??
      (activeRegion === "header"
        ? createDefaultHeaderDesign(draft.pageSize, draft.pageOrientation)
        : createDefaultFooterDesign(draft.pageSize, draft.pageOrientation))
    );
  }, [activeRegion, draft]);

  const updateActiveDoc = useCallback(
    (updater: (doc: PdfDesignDocument) => PdfDesignDocument, commit = true) => {
      if (!draft) return;
      const current =
        (activeRegion === "header" ? draft.headerDesign : draft.footerDesign) ?? activeDoc;
      const nextDoc = updater(current);
      const nextDraft: UpdateCompanyPdfSettingsRequest = {
        ...draft,
        ...(activeRegion === "header" ? { headerDesign: nextDoc } : { footerDesign: nextDoc }),
      };
      if (commit) {
        commitDraft(nextDraft);
      } else {
        setDraft(nextDraft);
        setDirty(true);
      }
    },
    [activeDoc, activeRegion, commitDraft, draft]
  );

  const handleLiveElementsChange = useCallback(
    (region: "header" | "footer", elements: PdfCanvasElement[], commit: boolean) => {
      if (!draft) return;
      const current =
        (region === "header" ? draft.headerDesign : draft.footerDesign) ??
        createDefaultHeaderDesign(draft.pageSize, draft.pageOrientation);
      const nextDraft: UpdateCompanyPdfSettingsRequest = {
        ...draft,
        ...(region === "header"
          ? { headerDesign: { ...current, elements } }
          : { footerDesign: { ...current, elements } }),
      };
      if (commit) {
        commitDraft(nextDraft);
      } else {
        setDraft(nextDraft);
        setDirty(true);
      }
    },
    [commitDraft, draft]
  );

  const handleLiveHeightChange = useCallback(
    (region: "header" | "footer", height: number, commit: boolean) => {
      if (!draft) return;
      const current =
        (region === "header" ? draft.headerDesign : draft.footerDesign) ??
        createDefaultHeaderDesign(draft.pageSize, draft.pageOrientation);
      const clampedElements = (current.elements ?? []).map((el) =>
        clampElementToBounds(el, current.width, height)
      );
      const nextDraft: UpdateCompanyPdfSettingsRequest = {
        ...draft,
        ...(region === "header"
          ? { headerDesign: { ...current, height, elements: clampedElements } }
          : { footerDesign: { ...current, height, elements: clampedElements } }),
      };
      if (commit) {
        commitDraft(nextDraft);
      } else {
        setDraft(nextDraft);
        setDirty(true);
      }
    },
    [commitDraft, draft]
  );

  const handleAddElement = useCallback(
    (type: PdfElementType, overrides: Partial<PdfCanvasElement> = {}) => {
      const maxZ = (activeDoc.elements ?? []).reduce((m, e) => Math.max(m, e.zIndex ?? 0), 0);
      const logoDefaults: Partial<PdfCanvasElement> =
        type === "LOGO"
          ? {
              width: Math.min(defaultLogoWidthPt, activeDoc.width - 12),
              height: Math.min(defaultLogoHeightPt, activeDoc.height - 8),
            }
          : {};
      const el = createCanvasElement(type, activeDoc.width, activeDoc.height, maxZ + 1, {
        ...logoDefaults,
        ...overrides,
      });
      updateActiveDoc((doc) => ({ ...doc, elements: [...(doc.elements ?? []), el] }));
      setSelectedIds([el.id]);
    },
    [activeDoc, defaultLogoHeightPt, defaultLogoWidthPt, updateActiveDoc]
  );

  const handleUploadAsset = useCallback(
    async (rawFile: File): Promise<PdfAssetResponse | null> => {
      const validation = isValidPdfImageFile(rawFile);
      if (validation === "invalid_type") {
        toast.error("Only PNG, JPG, JPEG, or safe SVG images are allowed.");
        return null;
      }
      if (validation === "too_large") {
        toast.error("Image file exceeds 2 MB limit.");
        return null;
      }
      setUploadingAsset(true);
      try {
        const uploadable = await prepareImageFileForUpload(rawFile);
        const created = await pdfDesignApi.uploadAsset(uploadable);
        setAssets((prev) => [created, ...prev]);
        const { blob } = await pdfDesignApi.fetchAssetBlob(created.id);
        registerAssetUrl(created.id, URL.createObjectURL(blob));
        toast.success("Image uploaded to asset library.");
        return created;
      } catch (err) {
        toast.error(
          err instanceof ApiError
            ? err.message
            : err instanceof Error
              ? err.message
              : "Failed to upload image."
        );
        return null;
      } finally {
        setUploadingAsset(false);
      }
    },
    [registerAssetUrl, toast]
  );

  const handleInsertImageFile = useCallback(
    async (file: File) => {
      const uploaded = await handleUploadAsset(file);
      if (!uploaded) return;
      const ratio =
        uploaded.widthPx && uploaded.heightPx ? uploaded.widthPx / uploaded.heightPx : 1;
      const maxH = Math.max(24, Math.min(64, activeDoc.height - 12));
      const w = Math.min(activeDoc.width - 24, Math.round(maxH * ratio));
      const h = Math.round(w / ratio);
      handleAddElement("IMAGE", {
        name: uploaded.fileName,
        assetId: uploaded.id,
        width: Math.max(16, w),
        height: Math.max(16, Math.min(activeDoc.height - 8, h)),
      });
    },
    [activeDoc.height, activeDoc.width, handleAddElement, handleUploadAsset]
  );

  const handleDeleteAsset = useCallback(
    async (assetId: string) => {
      try {
        await pdfDesignApi.deleteAsset(assetId);
        setAssets((prev) => prev.filter((a) => a.id !== assetId));
        setAssetUrls((prev) => {
          const old = prev[assetId];
          if (old) URL.revokeObjectURL(old);
          const next = { ...prev };
          delete next[assetId];
          assetUrlsRef.current = next;
          return next;
        });
        toast.success("Asset deleted.");
      } catch (err) {
        toast.error(err instanceof ApiError ? err.message : "Failed to delete asset.");
      }
    },
    [toast]
  );

  const handleUpdateElement = useCallback(
    (id: string, patch: Partial<PdfCanvasElement>) => {
      updateActiveDoc((doc) => ({
        ...doc,
        elements: (doc.elements ?? []).map((el) => {
          if (el.id !== id) return el;
          const merged = { ...el, ...patch };
          const geometryChanged =
            patch.x !== undefined ||
            patch.y !== undefined ||
            patch.width !== undefined ||
            patch.height !== undefined;
          return geometryChanged ? clampElementToBounds(merged, doc.width, doc.height) : merged;
        }),
      }));
    },
    [updateActiveDoc]
  );

  const handleDeleteIds = useCallback(
    (ids: string[]) => {
      if (ids.length === 0) return;
      updateActiveDoc((doc) => ({
        ...doc,
        elements: (doc.elements ?? []).filter((el) => !ids.includes(el.id)),
      }));
      setSelectedIds([]);
    },
    [updateActiveDoc]
  );

  const handleDuplicateSelected = useCallback(() => {
    if (selectedIds.length === 0) return;
    const { elements, newIds } = duplicateElements(
      activeDoc.elements ?? [],
      selectedIds,
      activeDoc.width,
      activeDoc.height
    );
    updateActiveDoc((doc) => ({ ...doc, elements }));
    setSelectedIds(newIds);
  }, [activeDoc, selectedIds, updateActiveDoc]);

  const handleCopy = useCallback(() => {
    const picked = (activeDoc.elements ?? []).filter((el) => selectedIds.includes(el.id));
    if (picked.length > 0) setClipboard(cloneDeep(picked));
  }, [activeDoc.elements, selectedIds]);

  const handlePaste = useCallback(() => {
    if (clipboard.length === 0) return;
    const maxZ = (activeDoc.elements ?? []).reduce((m, e) => Math.max(m, e.zIndex ?? 0), 0);
    const pasted: PdfCanvasElement[] = clipboard.map((el, idx) =>
      clampElementToBounds(
        {
          ...cloneDeep(el),
          id: uid(el.type.toLowerCase()),
          x: el.x + 10,
          y: el.y + 10,
          zIndex: maxZ + idx + 1,
          locked: false,
          groupId: null,
        },
        activeDoc.width,
        activeDoc.height
      )
    );
    updateActiveDoc((doc) => ({ ...doc, elements: [...(doc.elements ?? []), ...pasted] }));
    setSelectedIds(pasted.map((p) => p.id));
  }, [activeDoc, clipboard, updateActiveDoc]);

  const handleChangePage = useCallback(
    (patch: {
      pageSize?: PdfPageSize;
      pageOrientation?: PdfPageOrientation;
      headerEnabled?: boolean;
      footerEnabled?: boolean;
    }) => {
      if (!draft) return;
      const nextPageSize = patch.pageSize ?? draft.pageSize ?? "A4";
      const nextOri = patch.pageOrientation ?? draft.pageOrientation ?? "PORTRAIT";
      const nextWidth = getPrintableWidth(
        nextPageSize,
        nextOri,
        draft.headerDesign?.marginLeft ?? 36,
        draft.headerDesign?.marginRight ?? 36
      );
      const resizeDoc = (doc?: PdfDesignDocument): PdfDesignDocument | undefined => {
        if (!doc) return undefined;
        return {
          ...doc,
          width: nextWidth,
          elements: (doc.elements ?? []).map((el) =>
            clampElementToBounds(el, nextWidth, doc.height)
          ),
        };
      };
      commitDraft({
        ...draft,
        ...patch,
        headerDesign:
          patch.pageSize || patch.pageOrientation ? resizeDoc(draft.headerDesign) : draft.headerDesign,
        footerDesign:
          patch.pageSize || patch.pageOrientation ? resizeDoc(draft.footerDesign) : draft.footerDesign,
      });
    },
    [commitDraft, draft]
  );

  // Keyboard shortcuts
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const isInput =
        target &&
        (target.tagName === "INPUT" ||
          target.tagName === "TEXTAREA" ||
          target.tagName === "SELECT" ||
          target.isContentEditable);
      if (isInput) return;

      const mod = e.ctrlKey || e.metaKey;
      if (mod && e.key.toLowerCase() === "z" && !e.shiftKey) {
        e.preventDefault();
        handleUndo();
      } else if ((mod && e.key.toLowerCase() === "y") || (mod && e.shiftKey && e.key.toLowerCase() === "z")) {
        e.preventDefault();
        handleRedo();
      } else if (mod && e.key.toLowerCase() === "c") {
        handleCopy();
      } else if (mod && e.key.toLowerCase() === "v") {
        handlePaste();
      } else if (mod && e.key.toLowerCase() === "d") {
        e.preventDefault();
        handleDuplicateSelected();
      } else if (mod && e.key.toLowerCase() === "g" && !e.shiftKey) {
        e.preventDefault();
        updateActiveDoc((doc) => ({ ...doc, elements: groupElements(doc.elements ?? [], selectedIds) }));
      } else if (mod && e.shiftKey && e.key.toLowerCase() === "g") {
        e.preventDefault();
        updateActiveDoc((doc) => ({ ...doc, elements: ungroupElements(doc.elements ?? [], selectedIds) }));
      } else if ((e.key === "Delete" || e.key === "Backspace") && selectedIds.length > 0) {
        e.preventDefault();
        handleDeleteIds(selectedIds);
      } else if (e.key === "Escape") {
        setSelectedIds([]);
      } else if (
        ["ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight"].includes(e.key) &&
        selectedIds.length > 0
      ) {
        e.preventDefault();
        const step = e.shiftKey ? 5 : 1;
        const dx = e.key === "ArrowLeft" ? -step : e.key === "ArrowRight" ? step : 0;
        const dy = e.key === "ArrowUp" ? -step : e.key === "ArrowDown" ? step : 0;
        updateActiveDoc((doc) => ({
          ...doc,
          elements: (doc.elements ?? []).map((el) =>
            selectedIds.includes(el.id) && !el.locked
              ? clampElementToBounds({ ...el, x: el.x + dx, y: el.y + dy }, doc.width, doc.height)
              : el
          ),
        }));
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [
    handleCopy,
    handleDeleteIds,
    handleDuplicateSelected,
    handlePaste,
    handleRedo,
    handleUndo,
    selectedIds,
    updateActiveDoc,
  ]);

  const handleSave = async () => {
    if (!draft) return;
    setSaving(true);
    try {
      const saved = await pdfDesignApi.update(draft);
      setSettings(saved);
      const nextDraft: UpdateCompanyPdfSettingsRequest = {
        pageSize: saved.pageSize,
        pageOrientation: saved.pageOrientation,
        headerEnabled: saved.headerEnabled,
        headerDesign: saved.headerDesign,
        footerEnabled: saved.footerEnabled,
        footerDesign: saved.footerDesign,
      };
      setDraft(nextDraft);
      lastCommittedRef.current = cloneDeep(nextDraft);
      setDirty(false);
      toast.success("PDF header & footer design saved.");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "Failed to save PDF design.");
    } finally {
      setSaving(false);
    }
  };

  const handleReset = async () => {
    setSaving(true);
    try {
      const saved = await pdfDesignApi.reset();
      setSettings(saved);
      const nextDraft: UpdateCompanyPdfSettingsRequest = {
        pageSize: saved.pageSize,
        pageOrientation: saved.pageOrientation,
        headerEnabled: saved.headerEnabled,
        headerDesign: saved.headerDesign,
        footerEnabled: saved.footerEnabled,
        footerDesign: saved.footerDesign,
      };
      setDraft(nextDraft);
      lastCommittedRef.current = cloneDeep(nextDraft);
      setSelectedIds([]);
      setPast([]);
      setFuture([]);
      setDirty(false);
      setResetConfirmOpen(false);
      toast.success("PDF design reset to default.");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "Failed to reset PDF design.");
    } finally {
      setSaving(false);
    }
  };

  const warnings = useMemo(() => {
    if (!draft) return [];
    const availableIds = new Set(assets.map((a) => a.id));
    return [
      ...(draft.headerDesign
        ? validateDesign(draft.headerDesign, draft.headerDesign.width, draft.headerDesign.height, availableIds)
        : []),
      ...(draft.footerDesign
        ? validateDesign(draft.footerDesign, draft.footerDesign.width, draft.footerDesign.height, availableIds)
        : []),
    ];
  }, [assets, draft]);

  if (loading || !draft || !draft.headerDesign || !draft.footerDesign) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">
        Loading PDF Header &amp; Footer Editor...
      </div>
    );
  }

  const selectedSingle =
    selectedIds.length === 1
      ? (activeDoc.elements ?? []).find((e) => e.id === selectedIds[0]) ?? null
      : null;

  return (
    <div className="space-y-3">
      {/* Status Banner */}
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => {
              setActiveRegion("header");
              setSelectedIds([]);
            }}
            className={`rounded-lg px-3 py-1.5 font-bold ${
              activeRegion === "header"
                ? "bg-slate-900 text-white"
                : "border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
            }`}
          >
            Header
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveRegion("footer");
              setSelectedIds([]);
            }}
            className={`rounded-lg px-3 py-1.5 font-bold ${
              activeRegion === "footer"
                ? "bg-slate-900 text-white"
                : "border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
            }`}
          >
            Footer
          </button>
          {settings?.customized && (
            <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 text-[11px] font-semibold text-emerald-700">
              Custom Design Active
            </span>
          )}
        </div>
        <span className="text-[11px] text-slate-500">
          Shortcuts: Ctrl+Z/Y undo/redo · Ctrl+C/V/D copy/paste/dup · Arrows nudge · Shift+Click multi-select
        </span>
      </div>

      {warnings.some((w) => w.severity === "error") && (
        <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{warnings.find((w) => w.severity === "error")?.message}</span>
        </div>
      )}

      <PdfEditorToolbar
        activeRegion={activeRegion}
        pageSize={draft.pageSize || "A4"}
        pageOrientation={draft.pageOrientation || "PORTRAIT"}
        selectedSingle={selectedSingle}
        selectedCount={selectedIds.length}
        canUndo={past.length > 0}
        canRedo={future.length > 0}
        canPaste={clipboard.length > 0}
        zoom={zoom}
        showRulers={showRulers}
        showGrid={showGrid}
        snapEnabled={snapEnabled}
        dirty={dirty}
        saving={saving}
        onAddElement={handleAddElement}
        onInsertImageFile={(file) => void handleInsertImageFile(file)}
        onUpdateSelected={(patch) => selectedSingle && handleUpdateElement(selectedSingle.id, patch)}
        onUndo={handleUndo}
        onRedo={handleRedo}
        onCopy={handleCopy}
        onPaste={handlePaste}
        onDuplicate={handleDuplicateSelected}
        onDelete={() => handleDeleteIds(selectedIds)}
        onZoomChange={setZoom}
        onToggleRulers={() => setShowRulers((v) => !v)}
        onToggleGrid={() => setShowGrid((v) => !v)}
        onToggleSnap={() => setSnapEnabled((v) => !v)}
        onApplyPreset={(design) => {
          updateActiveDoc(() => design);
          setSelectedIds([]);
        }}
        onReset={() => setResetConfirmOpen(true)}
        onOpenPreview={() => setPreviewOpen(true)}
        onSave={() => void handleSave()}
      />

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <div className="xl:col-span-8">
          <PdfEditorCanvas
            pageSize={draft.pageSize || "A4"}
            pageOrientation={draft.pageOrientation || "PORTRAIT"}
            headerEnabled={draft.headerEnabled !== false}
            footerEnabled={draft.footerEnabled !== false}
            headerDesign={draft.headerDesign}
            footerDesign={draft.footerDesign}
            activeRegion={activeRegion}
            selectedIds={selectedIds}
            zoom={zoom}
            showRulers={showRulers}
            showGrid={showGrid}
            snapEnabled={snapEnabled}
            company={company}
            logoUrl={logoUrl}
            assetUrls={assetUrls}
            onSelectRegion={setActiveRegion}
            onSelectIds={setSelectedIds}
            onLiveElementsChange={handleLiveElementsChange}
            onLiveHeightChange={handleLiveHeightChange}
          />
        </div>

        <div className="xl:col-span-4">
          <PdfElementPropertiesPanel
            activeRegion={activeRegion}
            activeDoc={activeDoc}
            pageSize={draft.pageSize || "A4"}
            pageOrientation={draft.pageOrientation || "PORTRAIT"}
            headerEnabled={draft.headerEnabled !== false}
            footerEnabled={draft.footerEnabled !== false}
            selectedIds={selectedIds}
            logoUrl={logoUrl}
            assets={assets}
            assetUrls={assetUrls}
            uploadingAsset={uploadingAsset}
            onSelect={setSelectedIds}
            onUpdateElement={handleUpdateElement}
            onAlign={(dir: AlignDirection) =>
              updateActiveDoc((doc) => ({
                ...doc,
                elements: alignElements(doc.elements ?? [], selectedIds, dir, doc.width, doc.height),
              }))
            }
            onDistribute={(axis) =>
              updateActiveDoc((doc) => ({
                ...doc,
                elements: distributeElements(doc.elements ?? [], selectedIds, axis),
              }))
            }
            onGroup={() =>
              updateActiveDoc((doc) => ({
                ...doc,
                elements: groupElements(doc.elements ?? [], selectedIds),
              }))
            }
            onUngroup={() =>
              updateActiveDoc((doc) => ({
                ...doc,
                elements: ungroupElements(doc.elements ?? [], selectedIds),
              }))
            }
            onDuplicateSelected={handleDuplicateSelected}
            onDeleteIds={handleDeleteIds}
            onReorderLayer={(id: string, action: LayerAction) =>
              updateActiveDoc((doc) => ({
                ...doc,
                elements: reorderLayer(doc.elements ?? [], [id], action),
              }))
            }
            onToggleLock={(id) =>
              handleUpdateElement(id, {
                locked: !(activeDoc.elements ?? []).find((e) => e.id === id)?.locked,
              })
            }
            onToggleVisible={(id) =>
              handleUpdateElement(id, {
                visible: (activeDoc.elements ?? []).find((e) => e.id === id)?.visible === false,
              })
            }
            onChangePage={handleChangePage}
            onChangeDoc={(patch) => {
              updateActiveDoc((doc) => {
                const nextW = patch.width ?? doc.width;
                const nextH = patch.height ?? doc.height;
                const clamped =
                  patch.width !== undefined || patch.height !== undefined
                    ? (doc.elements ?? []).map((el) => clampElementToBounds(el, nextW, nextH))
                    : doc.elements ?? [];
                return { ...doc, ...patch, elements: clamped };
              });
            }}
            onUploadAsset={handleUploadAsset}
            onDeleteAsset={handleDeleteAsset}
          />
        </div>
      </div>

      <PdfLivePreview
        open={previewOpen}
        onClose={() => setPreviewOpen(false)}
        company={company}
        logoUrl={logoUrl}
        assetUrls={assetUrls}
        settingsDraft={draft}
        warnings={warnings}
      />

      <ConfirmDialog
        open={resetConfirmOpen}
        onClose={() => setResetConfirmOpen(false)}
        onConfirm={() => void handleReset()}
        title="Reset PDF design to default?"
        message="This will replace your custom header and footer canvas designs with the default layout."
        confirmLabel="Reset to Default"
        variant="danger"
        loading={saving}
      />
    </div>
  );
}
