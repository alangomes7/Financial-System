import assert from "node:assert/strict";
import test from "node:test";
import {
  isValidCustomerPhotoFile,
  isValidReminderAttachmentFile,
  MAX_REMINDER_ATTACHMENT_SIZE_BYTES,
  MAX_UPLOAD_SIZE_BYTES,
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
