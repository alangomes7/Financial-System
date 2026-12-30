import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { en } from "../src/lib/translations/en.ts";
import { ptBR } from "../src/lib/translations/pt-BR.ts";
import {
  buildWhatsAppDocumentMessage,
  buildWhatsAppShareUrl,
  formatProductNamesForMessage,
  isValidWhatsAppShareUrl,
  normalizeWhatsAppPhone,
  openCustomerWhatsApp,
  openWhatsAppUrl,
  resetWhatsAppOpenGuard,
} from "../src/lib/whatsapp-share.ts";

test("formatProductNamesForMessage handles empty, single, multiple, and duplicate products", () => {
  assert.equal(formatProductNamesForMessage(null), "");
  assert.equal(formatProductNamesForMessage([]), "");
  assert.equal(formatProductNamesForMessage([{ productName: "   " }, { productName: null }]), "");

  assert.equal(formatProductNamesForMessage([{ productName: "Canário Real" }]), "Canário Real");
  assert.equal(
    formatProductNamesForMessage([{ productName: "Canário Real" }, { productName: "canário real " }]),
    "Canário Real"
  );
  assert.equal(
    formatProductNamesForMessage(
      [{ productName: "Canário Real" }, { productName: "Gaiola Luxo" }],
      "e"
    ),
    "Canário Real e Gaiola Luxo"
  );
  assert.equal(
    formatProductNamesForMessage(
      [{ productName: "Canário Real" }, { productName: "Gaiola Luxo" }],
      "and"
    ),
    "Canário Real and Gaiola Luxo"
  );
  assert.equal(
    formatProductNamesForMessage(
      [
        { productName: "Canário Real" },
        { productName: "Gaiola Luxo" },
        { productName: "Ração Premium" },
      ],
      "e"
    ),
    "Canário Real, Gaiola Luxo e Ração Premium"
  );
  assert.equal(
    formatProductNamesForMessage(
      [
        { productName: "Canário Real" },
        { productName: "Gaiola Luxo" },
        { productName: "Ração Premium" },
      ],
      "and"
    ),
    "Canário Real, Gaiola Luxo and Ração Premium"
  );
});

test("buildWhatsAppDocumentMessage fills customer, products, reference, and filename", () => {
  const withProducts =
    "Olá {name}! Segue o resumo da sua compra de {products} {ref}. Estou enviando o documento em PDF ({file}) para você.";
  const withoutProducts =
    "Olá {name}! Segue o resumo da sua compra {ref}. Estou enviando o documento em PDF ({file}) para você.";

  const single = buildWhatsAppDocumentMessage({
    templateWithProducts: withProducts,
    templateWithoutProducts: withoutProducts,
    customerName: "Alan Gomes",
    products: formatProductNamesForMessage([{ productName: "Canário Real" }], "e"),
    ref: "#001",
    fileName: "resumo-venda-f5375083-20261218.pdf",
  });
  assert.equal(
    single,
    "Olá Alan Gomes! Segue o resumo da sua compra de Canário Real #001. Estou enviando o documento em PDF (resumo-venda-f5375083-20261218.pdf) para você."
  );

  const multiple = buildWhatsAppDocumentMessage({
    templateWithProducts: withProducts,
    templateWithoutProducts: withoutProducts,
    customerName: "Alan Gomes",
    products: formatProductNamesForMessage(
      [{ productName: "Canário Real" }, { productName: "Gaiola Luxo" }],
      "e"
    ),
    ref: "#002",
    fileName: "resumo-venda-abc12345-20261218.pdf",
  });
  assert.equal(
    multiple,
    "Olá Alan Gomes! Segue o resumo da sua compra de Canário Real e Gaiola Luxo #002. Estou enviando o documento em PDF (resumo-venda-abc12345-20261218.pdf) para você."
  );

  const fallback = buildWhatsAppDocumentMessage({
    templateWithProducts: withProducts,
    templateWithoutProducts: withoutProducts,
    customerName: "Alan Gomes",
    products: "",
    ref: "#003",
    fileName: "resumo-venda-def67890-20261218.pdf",
  });
  assert.equal(
    fallback,
    "Olá Alan Gomes! Segue o resumo da sua compra #003. Estou enviando o documento em PDF (resumo-venda-def67890-20261218.pdf) para você."
  );
});

test("buildWhatsAppShareUrl normalizes phone and encodes message", () => {
  assert.equal(normalizeWhatsAppPhone("(11) 99999-0001"), "5511999990001");
  assert.equal(normalizeWhatsAppPhone("11 3333-4444"), "551133334444");
  assert.equal(normalizeWhatsAppPhone("+55 (11) 99999-0001"), "5511999990001");
  assert.equal(normalizeWhatsAppPhone("+1 (555) 123-4567"), "15551234567");
  assert.equal(normalizeWhatsAppPhone("001 (555) 123-4567"), "15551234567");
  assert.equal(normalizeWhatsAppPhone("(11) 99999-ABCD"), null);
  assert.equal(normalizeWhatsAppPhone("12345"), null);
  assert.equal(normalizeWhatsAppPhone("1234567890123456"), null);
  assert.equal(normalizeWhatsAppPhone(""), null);

  const url = buildWhatsAppShareUrl("11999990001", "Olá Alan! #001");
  assert.equal(url, "https://wa.me/5511999990001?text=Ol%C3%A1%20Alan!%20%23001");
  assert.equal(buildWhatsAppShareUrl("invalid", "Oi"), null);
});

test("isValidWhatsAppShareUrl validates scheme, host, phone digits, and query", () => {
  assert.equal(isValidWhatsAppShareUrl("https://wa.me/5511999990001?text=Ol%C3%A1"), true);
  assert.equal(isValidWhatsAppShareUrl("https://wa.me/5511999990001"), true);
  assert.equal(isValidWhatsAppShareUrl("http://wa.me/5511999990001"), false);
  assert.equal(isValidWhatsAppShareUrl("javascript:alert(1)"), false);
  assert.equal(isValidWhatsAppShareUrl("https://evil.example/5511999990001"), false);
  assert.equal(isValidWhatsAppShareUrl("https://wa.me/12345"), false);
  assert.equal(isValidWhatsAppShareUrl("https://wa.me/5511999990001?text=hello world"), false);
  assert.equal(isValidWhatsAppShareUrl(" https://wa.me/5511999990001"), false);
});

test("openWhatsAppUrl uses desktop opener on Tauri and does not call browser opener", async () => {
  resetWhatsAppOpenGuard();
  const desktopCalls = [];
  let browserCalls = 0;

  const url = "https://wa.me/5511999990001?text=Ol%C3%A1";
  const result = await openWhatsAppUrl(url, {
    adapter: {
      isDesktop: () => true,
      openDesktopUrl: async (target) => {
        desktopCalls.push(target);
      },
      openBrowserUrl: () => {
        browserCalls += 1;
      },
      now: () => 1000,
    },
  });

  assert.deepEqual(result, { status: "opened" });
  assert.deepEqual(desktopCalls, [url]);
  assert.equal(browserCalls, 0);
});

test("openWhatsAppUrl uses browser opener on web and treats normal completion as opened", async () => {
  resetWhatsAppOpenGuard();
  const browserCalls = [];
  let desktopCalls = 0;

  const url = "https://wa.me/5511999990001?text=Ol%C3%A1";
  const result = await openWhatsAppUrl(url, {
    adapter: {
      isDesktop: () => false,
      openDesktopUrl: async () => {
        desktopCalls += 1;
      },
      openBrowserUrl: (target) => {
        browserCalls.push(target);
      },
      now: () => 5000,
    },
  });

  assert.deepEqual(result, { status: "opened" });
  assert.deepEqual(browserCalls, [url]);
  assert.equal(desktopCalls, 0);
});

test("openWhatsAppUrl prevents duplicate opens during cooldown and while in flight", async () => {
  resetWhatsAppOpenGuard();
  let currentTime = 10_000;
  let releaseOpen;
  let callCount = 0;

  const url = "https://wa.me/5511999990001?text=Ol%C3%A1";
  const adapter = {
    isDesktop: () => true,
    openDesktopUrl: () => {
      callCount += 1;
      return new Promise((resolve) => {
        releaseOpen = resolve;
      });
    },
    now: () => currentTime,
  };

  const firstPromise = openWhatsAppUrl(url, { adapter, cooldownMs: 1500 });
  const duplicateWhileInFlight = await openWhatsAppUrl(url, { adapter, cooldownMs: 1500 });
  assert.deepEqual(duplicateWhileInFlight, { status: "ignored_duplicate" });
  assert.equal(callCount, 1);

  releaseOpen();
  assert.deepEqual(await firstPromise, { status: "opened" });

  currentTime += 500;
  const duplicateInCooldown = await openWhatsAppUrl(url, { adapter, cooldownMs: 1500 });
  assert.deepEqual(duplicateInCooldown, { status: "ignored_duplicate" });
  assert.equal(callCount, 1);

  currentTime += 1500;
  const afterCooldownPromise = openWhatsAppUrl(url, { adapter, cooldownMs: 1500 });
  releaseOpen();
  assert.deepEqual(await afterCooldownPromise, { status: "opened" });
  assert.equal(callCount, 2);
});

test("openWhatsAppUrl returns error and redacts sensitive URL details from logs", async () => {
  resetWhatsAppOpenGuard();
  const logged = [];
  const phone = "5511999990001";
  const secretMessage = "PrivateInvoice123";
  const url = `https://wa.me/${phone}?text=${secretMessage}`;

  const result = await openWhatsAppUrl(url, {
    adapter: {
      isDesktop: () => true,
      openDesktopUrl: async () => {
        throw new Error(`OS failed to launch ${url}`);
      },
      now: () => 20_000,
      logError: (msg, detail) => {
        logged.push({ msg, detail: detail ?? "" });
      },
    },
  });

  assert.equal(result.status, "error");
  assert.equal(logged.length, 1);
  assert.equal(logged[0].detail.includes(phone), false);
  assert.equal(logged[0].detail.includes(secretMessage), false);
  assert.equal(logged[0].detail.includes("<redacted-url>"), true);
});

test("openWhatsAppUrl rejects invalid URL without calling desktop or browser opener", async () => {
  resetWhatsAppOpenGuard();
  let desktopCalled = false;
  let browserCalled = false;
  const logged = [];

  const result = await openWhatsAppUrl("javascript:alert(1)", {
    adapter: {
      isDesktop: () => true,
      openDesktopUrl: async () => {
        desktopCalled = true;
      },
      openBrowserUrl: () => {
        browserCalled = true;
      },
      logError: (msg) => {
        logged.push(msg);
      },
    },
  });

  assert.equal(result.status, "error");
  assert.equal(desktopCalled, false);
  assert.equal(browserCalled, false);
  assert.equal(logged.length, 1);
});

test("WhatsApp button labels, tooltips, and accessibility attributes use Abrir WhatsApp consistently", () => {
  assert.equal(ptBR.whatsappShare.generateAndShare, "Abrir WhatsApp");
  assert.equal(ptBR.whatsappShare.shareShort, "Abrir WhatsApp");
  assert.equal(en.whatsappShare.generateAndShare, "Open WhatsApp");
  assert.equal(en.whatsappShare.shareShort, "Open WhatsApp");

  const ptBrSrc = fs.readFileSync(path.resolve("src/lib/translations/pt-BR.ts"), "utf8");
  const enSrc = fs.readFileSync(path.resolve("src/lib/translations/en.ts"), "utf8");
  const componentSrc = fs.readFileSync(
    path.resolve("src/components/pdf/PdfShareActions.tsx"),
    "utf8"
  );
  const reservationsPageSrc = fs.readFileSync(
    path.resolve("src/app/reservations/page.tsx"),
    "utf8"
  );
  const reservationDetailSrc = fs.readFileSync(
    path.resolve("src/app/reservations/detail/page.tsx"),
    "utf8"
  );

  for (const oldLabel of [
    "Gerar e Enviar via WhatsApp",
    "Gerar e enviar no WhatsApp",
    "Generate & Share via WhatsApp",
  ]) {
    assert.equal(ptBrSrc.includes(oldLabel), false);
    assert.equal(enSrc.includes(oldLabel), false);
    assert.equal(componentSrc.includes(oldLabel), false);
  }

  assert.equal(componentSrc.includes("aria-label={t.whatsappShare.generateAndShare}"), true);
  assert.equal(
    componentSrc.includes("title={shareDisabledReason || t.whatsappShare.attachHint}"),
    true
  );
  assert.equal(componentSrc.includes("openCustomerWhatsApp("), true);
  assert.equal(componentSrc.includes("executeWhatsAppPdfShareFlow"), false);
  const openHandlerMatch = componentSrc.match(
    /const handleOpenWhatsApp = async \(\) => \{[\s\S]*?\n  \};/
  );
  assert.ok(openHandlerMatch, "PdfShareActions should define handleOpenWhatsApp");
  assert.equal(openHandlerMatch[0].includes("generate("), false);
  assert.equal(openHandlerMatch[0].includes("saveDownloadedFile"), false);
  assert.equal(openHandlerMatch[0].includes("fetchPdf"), false);
  assert.equal(componentSrc.includes("saveDownloadedFile({"), true);
  assert.equal(componentSrc.includes("setShareDialog"), false);
  assert.equal(reservationsPageSrc.includes("<PdfShareActions"), true);
  assert.equal(reservationDetailSrc.includes("<PdfShareActions"), true);
});

test("openCustomerWhatsApp opens customer WhatsApp directly with preserved message and no API send", async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => {
    throw new Error("WhatsApp flow must not call fetch/API automatically");
  };

  try {
    resetWhatsAppOpenGuard();
    const browserUrls = [];

    const expectedMessage = buildWhatsAppDocumentMessage({
      templateWithProducts: ptBR.whatsappShare.saleMessage,
      templateWithoutProducts: ptBR.whatsappShare.saleMessageFallback,
      customerName: "Maria Silva",
      products: formatProductNamesForMessage(
        [{ productName: "Canário Real" }, { productName: "Gaiola Luxo" }],
        ptBR.whatsappShare.productConjunction
      ),
      ref: "#001",
      fileName: "venda-001.pdf",
    });

    const result = await openCustomerWhatsApp({
      customerPhone: "(11) 99999-0001",
      message: expectedMessage,
      openOptions: {
        adapter: {
          isDesktop: () => false,
          openBrowserUrl: (target) => {
            browserUrls.push(target);
          },
          now: () => 30_000,
        },
      },
    });

    const expectedUrl = `https://wa.me/5511999990001?text=${encodeURIComponent(expectedMessage)}`;

    assert.equal(result.status, "opened");
    assert.equal(result.phone, "5511999990001");
    assert.equal(result.message, expectedMessage);
    assert.equal(result.whatsappUrl, expectedUrl);
    assert.deepEqual(browserUrls, [expectedUrl]);

    const parsed = new URL(browserUrls[0]);
    assert.equal(parsed.origin, "https://wa.me");
    assert.equal(parsed.pathname, "/5511999990001");
    assert.equal(parsed.searchParams.get("text"), expectedMessage);

    resetWhatsAppOpenGuard();
    const desktopUrls = [];
    const desktopResult = await openCustomerWhatsApp({
      customerPhone: "(11) 99999-0001",
      message: "Resumo venda-002.pdf",
      openOptions: {
        adapter: {
          isDesktop: () => true,
          openDesktopUrl: async (target) => {
            desktopUrls.push(target);
          },
          now: () => 40_000,
        },
      },
    });

    assert.equal(desktopResult.status, "opened");
    assert.equal(desktopResult.phone, "5511999990001");
    assert.deepEqual(desktopUrls, ["https://wa.me/5511999990001?text=Resumo%20venda-002.pdf"]);

    const apiSrc = fs.readFileSync(path.resolve("src/lib/api.ts"), "utf8");
    assert.equal(/whatsapp.*send|send.*whatsapp/i.test(apiSrc), false);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("openCustomerWhatsApp rejects invalid recipient phone without opening WhatsApp", async () => {
  resetWhatsAppOpenGuard();
  let openCalled = false;

  const invalidResult = await openCustomerWhatsApp({
    customerPhone: "123",
    message: "msg",
    openOptions: {
      adapter: {
        isDesktop: () => false,
        openBrowserUrl: () => {
          openCalled = true;
        },
      },
    },
  });

  assert.deepEqual(invalidResult, { status: "invalid_phone" });
  assert.equal(openCalled, false);
});
