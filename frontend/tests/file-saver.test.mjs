import assert from "node:assert/strict";
import test from "node:test";
import {
  buildDatedFileName,
  buildSaveFileFilters,
  bytesToBase64,
  ensureFileExtension,
  inferExtensionFromMimeType,
  sanitizeFileName,
  saveBlobFile,
  saveDownloadedFile,
} from "../src/lib/file-saver.ts";

test("file naming helpers sanitize unsafe characters, infer extensions, and build filters", () => {
  assert.equal(sanitizeFileName("vendas/2026:resumo?.pdf"), "vendas-2026-resumo-.pdf");
  assert.equal(sanitizeFileName("..", "fallback"), "fallback");
  assert.equal(inferExtensionFromMimeType("application/pdf; charset=utf-8"), "pdf");
  assert.equal(inferExtensionFromMimeType("text/csv"), "csv");
  assert.equal(
    inferExtensionFromMimeType(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    "xlsx"
  );
  assert.equal(ensureFileExtension("resumo-vendas", "application/pdf"), "resumo-vendas.pdf");
  assert.equal(ensureFileExtension("foto.png", "image/jpeg"), "foto.png");
  assert.equal(
    buildDatedFileName("resumo-vendas", "pdf", new Date(2026, 11, 18)),
    "resumo-vendas-20261218.pdf"
  );
  assert.deepEqual(buildSaveFileFilters("relatorio.csv", "text/csv"), [
    { name: "CSV Spreadsheet", extensions: ["csv"] },
  ]);
  assert.equal(bytesToBase64(new Uint8Array([72, 101, 108, 108, 111])), "SGVsbG8=");
});

test("saveDownloadedFile on Tauri desktop opens Save As dialog first and cancels without fetching", async () => {
  let fetchCalled = false;
  let writeCalled = false;
  let capturedRequest = null;

  const result = await saveDownloadedFile({
    title: "Save Sales Summary",
    defaultFileName: "resumo-vendas",
    mimeType: "application/pdf",
    fetchFile: async () => {
      fetchCalled = true;
      return { blob: new Blob(["%PDF"]), fileName: "resumo.pdf" };
    },
    adapter: {
      isDesktop: () => true,
      pickSavePath: async (req) => {
        capturedRequest = req;
        return null;
      },
      writeDesktopFile: async () => {
        writeCalled = true;
        return { path: "C:/tmp/resumo.pdf", fileName: "resumo.pdf", bytesWritten: 4 };
      },
    },
  });

  assert.deepEqual(result, { status: "cancelled" });
  assert.equal(fetchCalled, false);
  assert.equal(writeCalled, false);
  assert.deepEqual(capturedRequest, {
    title: "Save Sales Summary",
    defaultFileName: "resumo-vendas.pdf",
    defaultExtension: "pdf",
    filters: [{ name: "PDF Document", extensions: ["pdf"] }],
  });
});

test("saveDownloadedFile on Tauri desktop writes base64 payload to chosen path", async () => {
  let writtenPath = "";
  let writtenBase64 = "";

  const result = await saveDownloadedFile({
    title: "Download PDF",
    defaultFileName: "reserva-1234",
    mimeType: "application/pdf",
    fetchFile: async () => ({
      blob: new Blob(["%PDF-1.7"]),
      contentType: "application/pdf",
      fileName: "reserva-1234.pdf",
    }),
    adapter: {
      isDesktop: () => true,
      pickSavePath: async () => "D:\\Documents\\reserva-cliente.pdf",
      writeDesktopFile: async (path, dataBase64) => {
        writtenPath = path;
        writtenBase64 = dataBase64;
        return {
          path,
          fileName: "reserva-cliente.pdf",
          bytesWritten: 8,
        };
      },
    },
  });

  assert.equal(writtenPath, "D:\\Documents\\reserva-cliente.pdf");
  assert.equal(Buffer.from(writtenBase64, "base64").toString("utf8"), "%PDF-1.7");
  assert.deepEqual(result, {
    status: "saved",
    fileName: "reserva-cliente.pdf",
    filePath: "D:\\Documents\\reserva-cliente.pdf",
    bytesWritten: 8,
  });
});

test("saveDownloadedFile uses showSaveFilePicker when available and handles cancel & write", async () => {
  let abortedOnFetchError = false;
  let cancelledFetchCalled = false;

  const cancelled = await saveDownloadedFile({
    defaultFileName: "export.csv",
    mimeType: "text/csv",
    fetchFile: async () => {
      cancelledFetchCalled = true;
      return { blob: new Blob(["a,b"]) };
    },
    adapter: {
      isDesktop: () => false,
      showSaveFilePicker: async () => {
        const err = new Error("User aborted");
        err.name = "AbortError";
        throw err;
      },
    },
  });
  assert.deepEqual(cancelled, { status: "cancelled" });
  assert.equal(cancelledFetchCalled, false);

  let wroteBlob = null;
  let closed = false;
  const saved = await saveBlobFile({
    blob: new Blob(["pdf-content"]),
    defaultFileName: "comprovante.pdf",
    mimeType: "application/pdf",
    adapter: {
      isDesktop: () => false,
      showSaveFilePicker: async () => ({
        name: "comprovante-custom.pdf",
        createWritable: async () => ({
          write: async (b) => {
            wroteBlob = b;
          },
          close: async () => {
            closed = true;
          },
          abort: async () => {},
        }),
      }),
    },
  });
  assert.deepEqual(saved, { status: "saved", fileName: "comprovante-custom.pdf" });
  assert.equal(closed, true);
  assert.equal(await wroteBlob.text(), "pdf-content");

  await assert.rejects(
    saveDownloadedFile({
      defaultFileName: "broken.pdf",
      mimeType: "application/pdf",
      fetchFile: async () => {
        throw new Error("Network failure");
      },
      adapter: {
        isDesktop: () => false,
        showSaveFilePicker: async () => ({
          name: "broken.pdf",
          createWritable: async () => ({
            write: async () => {},
            close: async () => {},
            abort: async () => {
              abortedOnFetchError = true;
            },
          }),
        }),
      },
    }),
    /Network failure/
  );
  assert.equal(abortedOnFetchError, true);
});

test("saveDownloadedFile falls back to browser anchor download when pickers are unavailable", async () => {
  let triggeredName = "";
  let triggeredBlob = null;

  const result = await saveDownloadedFile({
    defaultFileName: "anexo",
    mimeType: "image/png",
    fetchFile: async () => ({
      blob: new Blob(["png-data"], { type: "image/png" }),
      fileName: "foto-comprovante.png",
      contentType: "image/png",
    }),
    adapter: {
      isDesktop: () => false,
      triggerBrowserDownload: (blob, fileName) => {
        triggeredName = fileName;
        triggeredBlob = blob;
      },
    },
  });

  assert.equal(triggeredName, "foto-comprovante.png");
  assert.equal(await triggeredBlob.text(), "png-data");
  assert.deepEqual(result, { status: "saved", fileName: "foto-comprovante.png" });
});
