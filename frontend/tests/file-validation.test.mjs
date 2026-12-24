import assert from "node:assert/strict";
import test from "node:test";
import {
  isValidCompanyLogoFile,
  isValidCustomerPhotoFile,
  isValidHexColor,
  isValidPdfImageFile,
  isValidReminderAttachmentFile,
  MAX_COMPANY_LOGO_SIZE_BYTES,
  MAX_REMINDER_ATTACHMENT_SIZE_BYTES,
  MAX_UPLOAD_SIZE_BYTES,
  validateSafeSvgText,
} from "../src/lib/file-validation.ts";

test("customer photo validation accepts JPG/PNG/WEBP <= 500 KB and rejects PDF or oversized", () => {
  assert.equal(MAX_UPLOAD_SIZE_BYTES, 512_000);
  assert.equal(
    isValidCustomerPhotoFile({ name: "photo.jpg", type: "image/jpeg", size: 512_000 }),
    null
  );
  assert.equal(
    isValidCustomerPhotoFile({ name: "photo.png", type: "image/png", size: 1024 }),
    null
  );
  assert.equal(
    isValidCustomerPhotoFile({ name: "photo.webp", type: "image/webp", size: 2048 }),
    null
  );
  assert.equal(
    isValidCustomerPhotoFile({ name: "photo.png", type: "image/png", size: 512_001 }),
    "too_large"
  );
  assert.equal(
    isValidCustomerPhotoFile({ name: "doc.pdf", type: "application/pdf", size: 1024 }),
    "invalid_type"
  );
  assert.equal(
    isValidCustomerPhotoFile({ name: "empty.jpg", type: "image/jpeg", size: 0 }),
    "invalid_type"
  );
});

test("reminder attachment validation accepts PDF and images <= 10 MB and rejects invalid or oversized", () => {
  assert.equal(MAX_REMINDER_ATTACHMENT_SIZE_BYTES, 10_485_760);
  assert.equal(
    isValidReminderAttachmentFile({ name: "boleto.pdf", type: "application/pdf", size: 10_485_760 }),
    null
  );
  assert.equal(
    isValidReminderAttachmentFile({ name: "qr.png", type: "image/png", size: 4096 }),
    null
  );
  assert.equal(
    isValidReminderAttachmentFile({ name: "scan.jpeg", type: "image/jpeg", size: 4096 }),
    null
  );
  assert.equal(
    isValidReminderAttachmentFile({ name: "scan.webp", type: "image/webp", size: 4096 }),
    null
  );
  assert.equal(
    isValidReminderAttachmentFile({ name: "big.pdf", type: "application/pdf", size: 10_485_761 }),
    "too_large"
  );
  assert.equal(
    isValidReminderAttachmentFile({ name: "script.exe", type: "application/octet-stream", size: 1024 }),
    "invalid_type"
  );
});

test("company logo & PDF image validation accepts PNG/JPG/JPEG/SVG <= 2 MB and rejects invalid", () => {
  assert.equal(MAX_COMPANY_LOGO_SIZE_BYTES, 2 * 1024 * 1024);
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.png", type: "image/png", size: 1024 }),
    null
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.jpg", type: "image/jpeg", size: 1024 }),
    null
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.jpeg", type: "image/jpeg", size: 1024 }),
    null
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.svg", type: "image/svg+xml", size: 1024 }),
    null
  );
  assert.equal(
    isValidPdfImageFile({ name: "seal.PNG", type: "image/png", size: MAX_COMPANY_LOGO_SIZE_BYTES }),
    null
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.webp", type: "image/webp", size: 1024 }),
    "invalid_type"
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "logo.png", type: "image/png", size: MAX_COMPANY_LOGO_SIZE_BYTES + 1 }),
    "too_large"
  );
  assert.equal(
    isValidCompanyLogoFile({ name: "empty.png", type: "image/png", size: 0 }),
    "invalid_type"
  );
});

test("validateSafeSvgText accepts clean SVGs and rejects active scripts or handlers", () => {
  assert.equal(
    validateSafeSvgText('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><circle cx="50" cy="50" r="40"/></svg>'),
    true
  );
  assert.equal(
    validateSafeSvgText('<svg><script>alert(1)</script></svg>'),
    false
  );
  assert.equal(
    validateSafeSvgText('<svg onload="alert(1)"></svg>'),
    false
  );
  assert.equal(
    validateSafeSvgText('<svg><a href="javascript:alert(1)"></a></svg>'),
    false
  );
  assert.equal(validateSafeSvgText("<div>not svg</div>"), false);
});

test("hex color validation accepts #RRGGBB and rejects invalid values", () => {
  assert.equal(isValidHexColor("#312E81"), true);
  assert.equal(isValidHexColor(" #0f172a "), true);
  assert.equal(isValidHexColor("#312"), false);
  assert.equal(isValidHexColor("312E81"), false);
  assert.equal(isValidHexColor("#GGGGGG"), false);
});
