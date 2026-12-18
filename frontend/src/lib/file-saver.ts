import type {
  TauriSaveDialogRequest,
  TauriSavedFileInfo,
} from "./desktop-runtime";

export interface SaveFileFilter {
  name: string;
  extensions: string[];
}

export interface DownloadedFilePayload {
  blob: Blob;
  contentType?: string | null;
  fileName?: string | null;
}

export type SaveFileResult =
  | {
      status: "saved";
      fileName: string;
      filePath?: string;
      bytesWritten?: number;
    }
  | {
      status: "cancelled";
    };

export interface FileSaveAdapter {
  isDesktop?: () => boolean;
  pickSavePath?: (request: TauriSaveDialogRequest) => Promise<string | null>;
  writeDesktopFile?: (path: string, dataBase64: string) => Promise<TauriSavedFileInfo>;
  showSaveFilePicker?: (
    options: SaveFilePickerOptions
  ) => Promise<FileSystemFileHandle>;
  triggerBrowserDownload?: (blob: Blob, fileName: string) => void;
}

export interface SaveDownloadedFileOptions {
  fetchFile: () => Promise<DownloadedFilePayload>;
  defaultFileName: string;
  mimeType?: string | null;
  preferredExtension?: string | null;
  title?: string;
  filters?: SaveFileFilter[];
  pickerId?: string;
  adapter?: FileSaveAdapter;
}

export interface SaveBlobFileOptions {
  blob: Blob;
  defaultFileName: string;
  mimeType?: string | null;
  preferredExtension?: string | null;
  title?: string;
  filters?: SaveFileFilter[];
  pickerId?: string;
  adapter?: FileSaveAdapter;
}

interface FileSystemWritableStream {
  write: (data: Blob) => Promise<void>;
  close: () => Promise<void>;
  abort: () => Promise<void>;
}

interface FileSystemFileHandle {
  name: string;
  createWritable: () => Promise<FileSystemWritableStream>;
}

interface SaveFilePickerType {
  description?: string;
  accept: Record<string, string[]>;
}

interface SaveFilePickerOptions {
  id?: string;
  suggestedName?: string;
  types?: SaveFilePickerType[];
  excludeAcceptAllOption?: boolean;
}

interface TauriWindow extends Window {
  __TAURI__?: {
    core?: {
      invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
    };
  };
  __TAURI_INTERNALS__?: {
    invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
  };
  showSaveFilePicker?: (
    options?: SaveFilePickerOptions
  ) => Promise<FileSystemFileHandle>;
}

const MIME_TO_EXTENSION: Record<string, { ext: string; label: string }> = {
  "application/pdf": { ext: "pdf", label: "PDF Document" },
  "text/csv": { ext: "csv", label: "CSV Spreadsheet" },
  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": {
    ext: "xlsx",
    label: "Excel Workbook",
  },
  "application/vnd.ms-excel": { ext: "xls", label: "Excel 97-2003" },
  "image/jpeg": { ext: "jpg", label: "JPEG Image" },
  "image/png": { ext: "png", label: "PNG Image" },
  "image/webp": { ext: "webp", label: "WebP Image" },
  "image/gif": { ext: "gif", label: "GIF Image" },
  "application/json": { ext: "json", label: "JSON File" },
  "text/plain": { ext: "txt", label: "Text File" },
  "application/zip": { ext: "zip", label: "ZIP Archive" },
};

const EXTENSION_TO_MIME: Record<string, { mime: string; label: string }> = {
  pdf: { mime: "application/pdf", label: "PDF Document" },
  csv: { mime: "text/csv", label: "CSV Spreadsheet" },
  xlsx: {
    mime: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    label: "Excel Workbook",
  },
  xls: { mime: "application/vnd.ms-excel", label: "Excel 97-2003" },
  jpg: { mime: "image/jpeg", label: "JPEG Image" },
  jpeg: { mime: "image/jpeg", label: "JPEG Image" },
  png: { mime: "image/png", label: "PNG Image" },
  webp: { mime: "image/webp", label: "WebP Image" },
  gif: { mime: "image/gif", label: "GIF Image" },
  json: { mime: "application/json", label: "JSON File" },
  txt: { mime: "text/plain", label: "Text File" },
  zip: { mime: "application/zip", label: "ZIP Archive" },
};

export function sanitizeFileName(raw: string, fallback = "download"): string {
  const cleaned = (raw || "")
    .trim()
    .replace(/[/\\:*?"<>|\x00-\x1f]/g, "-")
    .replace(/[. ]+$/g, "")
    .trim();
  if (!cleaned || cleaned === "." || cleaned === "..") {
    return fallback;
  }
  return cleaned;
}

export function inferExtensionFromMimeType(mimeType?: string | null): string | null {
  if (!mimeType) return null;
  const normalized = mimeType.split(";")[0]?.trim().toLowerCase();
  if (!normalized) return null;
  return MIME_TO_EXTENSION[normalized]?.ext ?? null;
}

function extractExtension(fileName: string): string | null {
  const idx = fileName.lastIndexOf(".");
  if (idx <= 0 || idx === fileName.length - 1) {
    return null;
  }
  return fileName.slice(idx + 1).toLowerCase();
}

export function ensureFileExtension(
  fileName: string,
  mimeType?: string | null,
  preferredExtension?: string | null
): string {
  const safe = sanitizeFileName(fileName);
  if (extractExtension(safe)) {
    return safe;
  }
  const normalizedPref = preferredExtension
    ? preferredExtension.trim().replace(/^\./, "").toLowerCase()
    : "";
  const ext = normalizedPref || inferExtensionFromMimeType(mimeType) || "";
  return ext ? `${safe}.${ext}` : safe;
}

export function buildDatedFileName(
  prefix: string,
  extension: string,
  date: Date = new Date()
): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  const safePrefix = sanitizeFileName(prefix, "file");
  const cleanExt = extension.trim().replace(/^\./, "").toLowerCase();
  return cleanExt ? `${safePrefix}-${y}${m}${d}.${cleanExt}` : `${safePrefix}-${y}${m}${d}`;
}

export function buildSaveFileFilters(
  fileName: string,
  mimeType?: string | null,
  preferredExtension?: string | null
): SaveFileFilter[] {
  const fromPref = preferredExtension
    ? preferredExtension.trim().replace(/^\./, "").toLowerCase()
    : "";
  const fromName = extractExtension(fileName) || "";
  const fromMime = inferExtensionFromMimeType(mimeType) || "";
  const ext = fromPref || fromName || fromMime;
  if (!ext) {
    return [];
  }
  const meta = EXTENSION_TO_MIME[ext];
  const extensions = ext === "jpg" || ext === "jpeg" ? ["jpg", "jpeg"] : [ext];
  return [
    {
      name: meta?.label || `${ext.toUpperCase()} File`,
      extensions,
    },
  ];
}

function buildBrowserPickerTypes(filters: SaveFileFilter[]): SaveFilePickerType[] | undefined {
  const types: SaveFilePickerType[] = [];
  for (const filter of filters) {
    const accept: Record<string, string[]> = {};
    for (const rawExt of filter.extensions) {
      const ext = rawExt.trim().replace(/^\./, "").toLowerCase();
      if (!ext) continue;
      const mime = EXTENSION_TO_MIME[ext]?.mime || "application/octet-stream";
      if (!accept[mime]) accept[mime] = [];
      accept[mime].push(`.${ext}`);
    }
    if (Object.keys(accept).length > 0) {
      types.push({ description: filter.name, accept });
    }
  }
  return types.length > 0 ? types : undefined;
}

export function bytesToBase64(bytes: Uint8Array): string {
  const chunkSize = 0x8000;
  let binary = "";
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...chunk);
  }
  if (typeof btoa === "function") {
    return btoa(binary);
  }
  return Buffer.from(bytes).toString("base64");
}

function getTauriInvoke():
  | (<T>(cmd: string, args?: Record<string, unknown>) => Promise<T>)
  | null {
  if (typeof window === "undefined") return null;
  const w = window as TauriWindow;
  return w.__TAURI__?.core?.invoke ?? w.__TAURI_INTERNALS__?.invoke ?? null;
}

function defaultTriggerBrowserDownload(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function resolveFileNameFromPath(filePath: string, fallback: string): string {
  const parts = filePath.split(/[/\\]/).filter(Boolean);
  return parts[parts.length - 1] || fallback;
}

function isAbortError(err: unknown): boolean {
  if (!err || typeof err !== "object") return false;
  return (err as { name?: string }).name === "AbortError";
}

function isPickerFallbackError(err: unknown): boolean {
  if (!err || typeof err !== "object") return false;
  const name = (err as { name?: string }).name;
  return name === "SecurityError" || name === "NotAllowedError" || name === "TypeError";
}

/**
 * Coordinates picking a destination (via Tauri native Save As dialog on desktop,
 * browser File System Access save picker when supported, or standard browser download),
 * generating/fetching the file only after the user confirms a destination, and writing it safely.
 */
export async function saveDownloadedFile(
  options: SaveDownloadedFileOptions
): Promise<SaveFileResult> {
  const {
    fetchFile,
    defaultFileName,
    mimeType,
    preferredExtension,
    title,
    filters,
    pickerId = "financial-system-downloads",
    adapter,
  } = options;

  const suggestedName = ensureFileExtension(
    defaultFileName,
    mimeType,
    preferredExtension
  );
  const effectiveFilters =
    filters && filters.length > 0
      ? filters
      : buildSaveFileFilters(suggestedName, mimeType, preferredExtension);
  const defaultExtension =
    (preferredExtension || "").trim().replace(/^\./, "").toLowerCase() ||
    extractExtension(suggestedName) ||
    inferExtensionFromMimeType(mimeType);

  const tauriInvoke = getTauriInvoke();
  const isDesktop = adapter?.isDesktop ? adapter.isDesktop() : Boolean(tauriInvoke);

  // 1. Standalone Desktop Runtime (Tauri native Save As dialog on Windows / Linux / macOS)
  if (isDesktop) {
    const pickSavePath =
      adapter?.pickSavePath ??
      ((req: TauriSaveDialogRequest) => {
        if (!tauriInvoke) {
          throw new Error("Tauri IPC bridge is unavailable.");
        }
        return tauriInvoke<string | null>("pick_save_file_path", { request: req });
      });

    const writeDesktopFile =
      adapter?.writeDesktopFile ??
      ((path: string, dataBase64: string) => {
        if (!tauriInvoke) {
          throw new Error("Tauri IPC bridge is unavailable.");
        }
        return tauriInvoke<TauriSavedFileInfo>("write_saved_file", { path, dataBase64 });
      });

    const chosenPath = await pickSavePath({
      title: title ?? null,
      defaultFileName: suggestedName,
      defaultExtension: defaultExtension ?? null,
      filters: effectiveFilters,
    });

    if (!chosenPath) {
      return { status: "cancelled" };
    }

    const payload = await fetchFile();
    const buffer = await payload.blob.arrayBuffer();
    const base64 = bytesToBase64(new Uint8Array(buffer));
    const saved = await writeDesktopFile(chosenPath, base64);

    return {
      status: "saved",
      fileName: saved.fileName || resolveFileNameFromPath(chosenPath, suggestedName),
      filePath: saved.path || chosenPath,
      bytesWritten: saved.bytesWritten,
    };
  }

  // 2. Web Browser: Native File System Access Save Picker when available
  const browserShowSavePicker =
    adapter?.showSaveFilePicker ??
    (typeof window !== "undefined" ? (window as TauriWindow).showSaveFilePicker : undefined);

  if (browserShowSavePicker) {
    try {
      const handle = await browserShowSavePicker({
        id: pickerId,
        suggestedName,
        types: buildBrowserPickerTypes(effectiveFilters),
      });

      const writable = await handle.createWritable();
      try {
        const payload = await fetchFile();
        await writable.write(payload.blob);
        await writable.close();
        return {
          status: "saved",
          fileName: handle.name || suggestedName,
        };
      } catch (innerErr) {
        await writable.abort().catch(() => undefined);
        throw innerErr;
      }
    } catch (err) {
      if (isAbortError(err)) {
        return { status: "cancelled" };
      }
      if (!isPickerFallbackError(err)) {
        throw err;
      }
    }
  }

  // 3. Browser fallback download mechanism
  const payload = await fetchFile();
  const finalName = ensureFileExtension(
    payload.fileName || suggestedName,
    payload.contentType || mimeType || payload.blob.type,
    preferredExtension
  );
  const triggerDownload = adapter?.triggerBrowserDownload ?? defaultTriggerBrowserDownload;
  triggerDownload(payload.blob, finalName);

  return {
    status: "saved",
    fileName: finalName,
  };
}

export function saveBlobFile(options: SaveBlobFileOptions): Promise<SaveFileResult> {
  return saveDownloadedFile({
    fetchFile: async () => ({
      blob: options.blob,
      fileName: options.defaultFileName,
      contentType: options.mimeType || options.blob.type,
    }),
    defaultFileName: options.defaultFileName,
    mimeType: options.mimeType || options.blob.type,
    preferredExtension: options.preferredExtension,
    title: options.title,
    filters: options.filters,
    pickerId: options.pickerId,
    adapter: options.adapter,
  });
}
