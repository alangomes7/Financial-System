export const MAX_UPLOAD_SIZE_BYTES = 512_000; // 500 KB
export const MAX_REMINDER_ATTACHMENT_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB
export const MAX_COMPANY_LOGO_SIZE_BYTES = 2 * 1024 * 1024; // 2 MB

export const CUSTOMER_PHOTO_MIME_TYPES = ["image/jpeg", "image/png", "image/webp"] as const;
export const CUSTOMER_PHOTO_EXTENSIONS = ["jpg", "jpeg", "png", "webp"] as const;

export const COMPANY_LOGO_MIME_TYPES = [
  "image/png",
  "image/jpeg",
  "image/svg+xml",
] as const;
export const COMPANY_LOGO_EXTENSIONS = ["png", "jpg", "jpeg", "svg"] as const;

export const REMINDER_ATTACHMENT_MIME_TYPES = [
  "application/pdf",
  "image/jpeg",
  "image/png",
  "image/webp",
] as const;
export const REMINDER_ATTACHMENT_EXTENSIONS = ["pdf", "jpg", "jpeg", "png", "webp"] as const;

export const MAX_REMINDER_ATTACHMENTS = 5;

function getExtension(fileName: string): string {
  const dot = fileName.lastIndexOf(".");
  if (dot < 0 || dot === fileName.length - 1) return "";
  return fileName.slice(dot + 1).toLowerCase();
}

function normalizeMime(mime: string): string {
  const lower = mime.trim().toLowerCase();
  return lower === "image/jpg" ? "image/jpeg" : lower;
}

export function isValidCustomerPhotoFile(file: {
  name: string;
  type: string;
  size: number;
}): "invalid_type" | "too_large" | null {
  if (file.size <= 0 || file.size > MAX_UPLOAD_SIZE_BYTES) {
    return file.size > MAX_UPLOAD_SIZE_BYTES ? "too_large" : "invalid_type";
  }
  const ext = getExtension(file.name);
  const mime = normalizeMime(file.type || "");
  const validExt = (CUSTOMER_PHOTO_EXTENSIONS as readonly string[]).includes(ext);
  const validMime = mime ? (CUSTOMER_PHOTO_MIME_TYPES as readonly string[]).includes(mime) : true;
  if (!validExt || !validMime) {
    return "invalid_type";
  }
  return null;
}

export function isValidReminderAttachmentFile(file: {
  name: string;
  type: string;
  size: number;
}): "invalid_type" | "too_large" | null {
  if (file.size <= 0 || file.size > MAX_REMINDER_ATTACHMENT_SIZE_BYTES) {
    return file.size > MAX_REMINDER_ATTACHMENT_SIZE_BYTES ? "too_large" : "invalid_type";
  }
  const ext = getExtension(file.name);
  const mime = normalizeMime(file.type || "");
  const validExt = (REMINDER_ATTACHMENT_EXTENSIONS as readonly string[]).includes(ext);
  const validMime = mime
    ? (REMINDER_ATTACHMENT_MIME_TYPES as readonly string[]).includes(mime)
    : true;
  if (!validExt || !validMime) {
    return "invalid_type";
  }
  return null;
}

export function isValidCompanyLogoFile(file: {
  name: string;
  type: string;
  size: number;
}): "invalid_type" | "too_large" | null {
  if (file.size <= 0 || file.size > MAX_COMPANY_LOGO_SIZE_BYTES) {
    return file.size > MAX_COMPANY_LOGO_SIZE_BYTES ? "too_large" : "invalid_type";
  }
  const ext = getExtension(file.name);
  const mime = normalizeMime(file.type || "");
  const validExt = (COMPANY_LOGO_EXTENSIONS as readonly string[]).includes(ext);
  const validMime = mime ? (COMPANY_LOGO_MIME_TYPES as readonly string[]).includes(mime) : true;
  if (!validExt || !validMime) {
    return "invalid_type";
  }
  return null;
}

export function isValidPdfImageFile(file: {
  name: string;
  type: string;
  size: number;
}): "invalid_type" | "too_large" | null {
  return isValidCompanyLogoFile(file);
}

const UNSAFE_SVG_PATTERN =
  /<\s*\/?\s*(script|iframe|foreignObject|object|embed|style|link)\b|javascript\s*:|\bon[a-z]+\s*=/i;

export function validateSafeSvgText(svgText: string): boolean {
  if (!svgText || !svgText.trim()) return false;
  if (!/<\s*svg\b/i.test(svgText)) return false;
  if (UNSAFE_SVG_PATTERN.test(svgText)) return false;
  return true;
}

/**
 * Prepares PNG, JPG, JPEG, or safe SVG image files for backend upload.
 * Safe SVGs are rasterized onto a high-resolution transparent PNG canvas so OpenPDF
 * can embed them crisply without accepting raw SVG XML on the server.
 */
export async function prepareImageFileForUpload(file: File): Promise<File> {
  const ext = getExtension(file.name);
  const mime = normalizeMime(file.type || "");
  const isSvg = ext === "svg" || mime === "image/svg+xml";
  if (!isSvg) {
    return file;
  }
  if (typeof document === "undefined") {
    throw new Error("SVG conversion requires a browser environment.");
  }
  const svgText = await file.text();
  if (!validateSafeSvgText(svgText)) {
    throw new Error("SVG contains unsupported or unsafe elements.");
  }
  const svgBlob = new Blob([svgText], { type: "image/svg+xml;charset=utf-8" });
  const objectUrl = URL.createObjectURL(svgBlob);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new window.Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error("Invalid SVG image."));
      el.src = objectUrl;
    });
    const natW = Math.max(1, img.naturalWidth || img.width || 512);
    const natH = Math.max(1, img.naturalHeight || img.height || 512);
    const maxDim = 1024;
    const scale = Math.min(2, maxDim / Math.max(natW, natH));
    const width = Math.max(1, Math.round(natW * scale));
    const height = Math.max(1, Math.round(natH * scale));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext("2d");
    if (!ctx) {
      throw new Error("Unable to initialize image canvas.");
    }
    ctx.clearRect(0, 0, width, height);
    ctx.drawImage(img, 0, 0, width, height);
    const pngBlob = await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob(
        (blob) => (blob ? resolve(blob) : reject(new Error("Failed to rasterize SVG."))),
        "image/png"
      );
    });
    const pngName = file.name.replace(/\.svg$/i, "") + ".png";
    return new File([pngBlob], pngName, { type: "image/png" });
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

export function isValidHexColor(value: string): boolean {
  return /^#[0-9A-Fa-f]{6}$/.test(value.trim());
}
