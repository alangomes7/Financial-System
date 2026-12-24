"use client";

import React, { useState } from "react";
import { AlertTriangle, Download } from "lucide-react";
import { Modal } from "@/components/ui/Modal";
import { pdfDesignApi } from "@/lib/api";
import { saveDownloadedFile } from "@/lib/file-saver";
import { useToast } from "@/lib/toast-context";
import type {
  CompanyResponse,
  PdfDesignDocument,
  UpdateCompanyPdfSettingsRequest,
} from "@/types/api";
import {
  DEFAULT_MARGIN_H,
  DEFAULT_MARGIN_V,
  getPageDimensions,
  PT_TO_PX,
  type DesignWarning,
} from "./canvas-engine";
import { PdfCanvasElementRenderer } from "./PdfCanvasElementRenderer";

interface PdfLivePreviewProps {
  open: boolean;
  onClose: () => void;
  company: CompanyResponse | null;
  logoUrl: string | null;
  assetUrls: Record<string, string>;
  settingsDraft: UpdateCompanyPdfSettingsRequest;
  warnings: DesignWarning[];
}

function PreviewCanvasBox({
  doc,
  scale,
  company,
  logoUrl,
  assetUrls,
  pageNumber,
  pageTotal,
  widthPx,
}: {
  doc?: PdfDesignDocument;
  scale: number;
  company: CompanyResponse | null;
  logoUrl: string | null;
  assetUrls: Record<string, string>;
  pageNumber: number;
  pageTotal: number;
  widthPx: number;
}) {
  if (!doc) return null;
  const heightPx = doc.height * scale;
  const boxScaleX = doc.width > 0 ? widthPx / (doc.width * scale) : 1;
  const effScale = scale * boxScaleX;
  return (
    <div
      style={{
        width: `${widthPx}px`,
        height: `${heightPx * boxScaleX}px`,
        backgroundColor: doc.backgroundColor || "#FFFFFF",
        opacity: doc.backgroundOpacity ?? 1,
        borderTop:
          (doc.borderTopWidth ?? 0) > 0
            ? `${(doc.borderTopWidth ?? 0) * effScale}px solid ${doc.borderTopColor || "#CBD5E1"}`
            : undefined,
        borderBottom:
          (doc.borderBottomWidth ?? 0) > 0
            ? `${(doc.borderBottomWidth ?? 0) * effScale}px solid ${doc.borderBottomColor || "#CBD5E1"}`
            : undefined,
        position: "relative",
        overflow: "hidden",
      }}
    >
      {[...(doc.elements ?? [])]
        .sort((a, b) => (a.zIndex ?? 0) - (b.zIndex ?? 0))
        .map((el) => {
          if (el.visible === false) return null;
          return (
            <div
              key={el.id}
              style={{
                position: "absolute",
                left: `${el.x * effScale}px`,
                top: `${el.y * effScale}px`,
                width: `${el.width * effScale}px`,
                height: `${el.height * effScale}px`,
                transform: el.rotation ? `rotate(${el.rotation}deg)` : undefined,
                transformOrigin: "center center",
              }}
            >
              <PdfCanvasElementRenderer
                element={el}
                scale={effScale}
                mode="preview"
                company={company}
                logoUrl={logoUrl}
                assetUrls={assetUrls}
                pageNumber={pageNumber}
                pageTotal={pageTotal}
              />
            </div>
          );
        })}
    </div>
  );
}

export function PdfLivePreview({
  open,
  onClose,
  company,
  logoUrl,
  assetUrls,
  settingsDraft,
  warnings,
}: PdfLivePreviewProps) {
  const toast = useToast();
  const [pageNumber, setPageNumber] = useState<1 | 2>(1);

  const handleDownloadSample = async () => {
    try {
      await saveDownloadedFile({
        title: "Save Sample PDF",
        defaultFileName: "pdf-design-preview.pdf",
        mimeType: "application/pdf",
        fetchFile: () => pdfDesignApi.previewPdf(settingsDraft),
      });
    } catch {
      toast.error("Failed to download sample PDF.");
    }
  };

  const pageSize = getPageDimensions(
    settingsDraft.pageSize || "A4",
    settingsDraft.pageOrientation || "PORTRAIT"
  );
  const previewScale = 0.72 * PT_TO_PX;
  const pageW = pageSize.width * previewScale;
  const pageH = pageSize.height * previewScale;
  const ml = (settingsDraft.headerDesign?.marginLeft ?? DEFAULT_MARGIN_H) * previewScale;
  const mr = (settingsDraft.headerDesign?.marginRight ?? DEFAULT_MARGIN_H) * previewScale;
  const mt = (settingsDraft.headerDesign?.marginTop ?? DEFAULT_MARGIN_V) * previewScale;
  const mb = (settingsDraft.footerDesign?.marginBottom ?? DEFAULT_MARGIN_V) * previewScale;
  const printableW = Math.max(100, pageW - ml - mr);

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Full-Page PDF Live Preview"
      subtitle="Live layout preview synchronized with your current header, footer, logo, and company profile."
      size="xl"
    >
      <div className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex overflow-hidden rounded-lg border border-slate-300 bg-white text-[11px] font-semibold">
            <button
              type="button"
              onClick={() => setPageNumber(1)}
              className={`px-2.5 py-1 ${pageNumber === 1 ? "bg-indigo-600 text-white" : "text-slate-600"}`}
            >
              Page 1
            </button>
            <button
              type="button"
              onClick={() => setPageNumber(2)}
              className={`px-2.5 py-1 ${pageNumber === 2 ? "bg-indigo-600 text-white" : "text-slate-600"}`}
            >
              Page 2
            </button>
          </div>

          <button
            type="button"
            onClick={() => void handleDownloadSample()}
            className="inline-flex items-center gap-1 rounded-lg bg-slate-900 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-slate-800"
          >
            <Download className="h-3 w-3" />
            <span>Download PDF</span>
          </button>
        </div>

        {warnings.length > 0 && (
          <div className="space-y-1 rounded-lg border border-amber-200 bg-amber-50 p-2.5 text-[11px] text-amber-800">
            {warnings.slice(0, 4).map((w, idx) => (
              <div key={idx} className="flex items-center gap-1.5">
                <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
                <span>{w.message}</span>
              </div>
            ))}
          </div>
        )}

        <div className="max-h-[68vh] overflow-auto rounded-xl border border-slate-200 bg-slate-200/70 p-6">
          <div
            className="mx-auto flex flex-col justify-between bg-white shadow-lg"
            style={{
              width: `${pageW}px`,
              minHeight: `${pageH}px`,
              padding: `${mt}px ${mr}px ${mb}px ${ml}px`,
              boxSizing: "border-box",
            }}
          >
            <div>
              {settingsDraft.headerEnabled !== false ? (
                <PreviewCanvasBox
                  doc={settingsDraft.headerDesign}
                  scale={previewScale}
                  company={company}
                  logoUrl={logoUrl}
                  assetUrls={assetUrls}
                  pageNumber={pageNumber}
                  pageTotal={2}
                  widthPx={printableW}
                />
              ) : (
                <div className="rounded border border-dashed border-slate-300 py-2 text-center text-[10px] text-slate-400">
                  Header disabled
                </div>
              )}

              <div className="my-6 space-y-2.5 px-1">
                <p className="text-xs font-bold text-slate-800">
                  {pageNumber === 1 ? "Página 1 — Conteúdo de Exemplo" : "Página 2 — Continuação"}
                </p>
                <div className="h-2 w-full rounded bg-slate-100" />
                <div className="h-2 w-5/6 rounded bg-slate-100" />
                <div className="h-2 w-4/5 rounded bg-slate-100" />
                <div className="mt-4 grid grid-cols-3 gap-2 rounded border border-slate-200 p-2 text-[10px] text-slate-500">
                  <span>Item Demonstrativo A</span>
                  <span>2</span>
                  <span className="text-right font-semibold">R$ 450,00</span>
                </div>
                <div className="grid grid-cols-3 gap-2 rounded border border-slate-200 p-2 text-[10px] text-slate-500">
                  <span>Item Demonstrativo B</span>
                  <span>1</span>
                  <span className="text-right font-semibold">R$ 1.200,00</span>
                </div>
              </div>
            </div>

            <div>
              {settingsDraft.footerEnabled !== false ? (
                <PreviewCanvasBox
                  doc={settingsDraft.footerDesign}
                  scale={previewScale}
                  company={company}
                  logoUrl={logoUrl}
                  assetUrls={assetUrls}
                  pageNumber={pageNumber}
                  pageTotal={2}
                  widthPx={printableW}
                />
              ) : (
                <div className="rounded border border-dashed border-slate-300 py-1.5 text-center text-[10px] text-slate-400">
                  Footer disabled
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </Modal>
  );
}
