export const MAX_UPLOAD_SIZE_BYTES = 512_000; // 500 KB
export const MAX_REMINDER_ATTACHMENT_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB
export const MAX_COMPANY_LOGO_SIZE_BYTES = 2 * 1024 * 1024; // 2 MB

export const CUSTOMER_PHOTO_MIME_TYPES = ["image/jpeg", "image/png", "image/webp"] as const;
export const CUSTOMER_PHOTO_EXTENSIONS = ["jpg", "jpeg", "png", "webp"] as const;

export const COMPANY_LOGO_MIME_TYPES = ["image/png"] as const;
export const COMPANY_LOGO_EXTENSIONS = ["png"] as const;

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

export function isValidHexColor(value: string): boolean {
  return /^#[0-9A-Fa-f]{6}$/.test(value.trim());
}
