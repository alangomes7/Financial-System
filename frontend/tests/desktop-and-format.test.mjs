import assert from "node:assert/strict";
import test from "node:test";
import {
  EVENT_DESKTOP_LOGOUT_REQUESTED,
  getApiBaseUrl,
  getDesktopApiToken,
  isDesktopMode,
  isTauriRuntime,
  listenDesktopEvent,
  setDesktopRuntimeConfig,
} from "../src/lib/desktop-runtime.ts";
import {
  AUTH_STORAGE_KEY,
  getStoredSession,
  hydrateStoredSession,
  parseStoredSessionJson,
  saveStoredSession,
} from "../src/lib/session-storage.ts";
import {
  cleanAddressDto,
  formatCep,
  formatCpf,
  formatCnpj,
  formatCurrency,
  formatFileSize,
  formatPhone,
  formatReferenceNumber,
  formatReservationInstallmentLabel,
  formatReservationPaymentLabel,
  formatSaleInstallmentLabel,
  formatSalePaymentLabel,
  formatTaxId,
  formatCompanyPrimaryDocument,
  formatCompanyPdfIdentificationLine,
  isValidCnpj,
  isValidCpf,
  isValidCtfNumber,
  isValidEmail,
  isValidPhone,
  isValidPostalCode,
  isValidStateCode,
} from "../src/lib/format.ts";

test("desktop runtime config switches between web default and desktop loopback", () => {
  setDesktopRuntimeConfig(null, null);
  assert.equal(getApiBaseUrl(), "http://localhost:8080");
  assert.equal(getDesktopApiToken(), null);
  assert.equal(isTauriRuntime(), false);
  assert.equal(isDesktopMode(), false);

  setDesktopRuntimeConfig("http://127.0.0.1:51234/", "secret-launch-token");
  assert.equal(getApiBaseUrl(), "http://127.0.0.1:51234");
  assert.equal(getDesktopApiToken(), "secret-launch-token");
  assert.equal(isDesktopMode(), true);

  setDesktopRuntimeConfig(null, null);
  assert.equal(getApiBaseUrl(), "http://localhost:8080");
  assert.equal(getDesktopApiToken(), null);
});

test("desktop secure auth persistence uses Tauri OS vault instead of localStorage and handles tray logout events", async () => {
  const localStore = new Map();
  let vaultPayload = null;
  const listeners = new Map();

  const mockWindow = {
    __TAURI__: {
      core: {
        invoke: async (cmd, args) => {
          if (cmd === "load_secure_auth_session") return vaultPayload;
          if (cmd === "save_secure_auth_session") {
            vaultPayload = args?.sessionJson ?? null;
            return;
          }
          if (cmd === "clear_secure_auth_session") {
            vaultPayload = null;
            return;
          }
          throw new Error(`Unexpected command: ${cmd}`);
        },
      },
      event: {
        listen: async (eventName, handler) => {
          listeners.set(eventName, handler);
          return () => listeners.delete(eventName);
        },
      },
    },
  };

  const mockLocalStorage = {
    getItem: (k) => (localStore.has(k) ? localStore.get(k) : null),
    setItem: (k, v) => localStore.set(k, String(v)),
    removeItem: (k) => localStore.delete(k),
  };

  const prevWindow = globalThis.window;
  const prevLocalStorage = globalThis.localStorage;
  globalThis.window = mockWindow;
  globalThis.localStorage = mockLocalStorage;

  try {
    assert.equal(isTauriRuntime(), true);

    const session = {
      accessToken: "jwt-access-1",
      refreshToken: "jwt-refresh-1",
      accountType: "COMPANY_ACCOUNT",
      accountId: "acc-1",
      companyId: "comp-1",
      email: "owner@company.local",
    };

    // Saving session in desktop mode stores in secure vault and never writes to localStorage
    saveStoredSession(session);
    await new Promise((r) => setTimeout(r, 10));

    assert.equal(localStore.has(AUTH_STORAGE_KEY), false);
    assert.ok(vaultPayload);
    assert.deepEqual(parseStoredSessionJson(vaultPayload), session);
    assert.deepEqual(getStoredSession(), session);

    // Simulating application restart (re-hydrating from OS credential vault)
    const restored = await hydrateStoredSession();
    assert.deepEqual(restored, session);
    assert.equal(localStore.has(AUTH_STORAGE_KEY), false);

    // Tray logout event listener delivers signal and unregisters cleanly
    let logoutTriggered = 0;
    const unlisten = await listenDesktopEvent(EVENT_DESKTOP_LOGOUT_REQUESTED, () => {
      logoutTriggered += 1;
      saveStoredSession(null);
    });

    const emitHandler = listeners.get(EVENT_DESKTOP_LOGOUT_REQUESTED);
    assert.ok(emitHandler);
    emitHandler({ event: EVENT_DESKTOP_LOGOUT_REQUESTED, id: 1, payload: null });
    await new Promise((r) => setTimeout(r, 10));

    assert.equal(logoutTriggered, 1);
    assert.equal(getStoredSession(), null);
    assert.equal(vaultPayload, null);

    unlisten();
    assert.equal(listeners.has(EVENT_DESKTOP_LOGOUT_REQUESTED), false);
  } finally {
    saveStoredSession(null);
    if (prevWindow === undefined) delete globalThis.window;
    else globalThis.window = prevWindow;
    if (prevLocalStorage === undefined) delete globalThis.localStorage;
    else globalThis.localStorage = prevLocalStorage;
  }
});

test("format helpers format Brazilian identifiers, phones, sizes, and addresses", () => {
  assert.equal(formatCpf("52998224725"), "529.982.247-25");
  assert.equal(formatCnpj("11222333000181"), "11.222.333/0001-81");
  assert.equal(formatTaxId("52998224725"), "529.982.247-25");
  assert.equal(formatTaxId("11222333000181"), "11.222.333/0001-81");
  assert.equal(formatCep("01001000"), "01001-000");
  assert.equal(formatPhone("5511999990001"), "+55 (11) 99999-0001");
  assert.equal(formatFileSize(1536), "1.5 KB");
  assert.match(formatCurrency(59.97), /59,97/);

  assert.equal(cleanAddressDto({ street: "  ", city: "" }), null);
  assert.deepEqual(
    cleanAddressDto({ street: " Av. Paulista ", state: "sp" }),
    {
      postalCode: null,
      street: "Av. Paulista",
      number: null,
      complement: null,
      neighborhood: null,
      city: null,
      state: "SP",
    }
  );
});

test("installment and transaction reference format helpers support pt-BR and en locales", () => {
  assert.equal(formatReferenceNumber(1, "abcdef12-0000"), "#001");
  assert.equal(formatReferenceNumber(42, "abcdef12-0000"), "#042");
  assert.equal(formatReferenceNumber(1005, "abcdef12-0000"), "#1005");
  assert.equal(formatReferenceNumber(null, "abcdef12-0000"), "#ABCDEF12");

  assert.equal(
    formatSaleInstallmentLabel(
      { saleNumber: 1, saleId: "abcdef12", installmentNumber: 1, totalInstallments: 3 },
      "en"
    ),
    "Sale #001 — Installment 1/3"
  );
  assert.equal(
    formatSaleInstallmentLabel(
      { saleNumber: 1, saleId: "abcdef12", installmentNumber: 2, totalInstallments: 3 },
      "pt-BR"
    ),
    "Venda #001 — Parcela 2/3"
  );
  assert.equal(
    formatSaleInstallmentLabel({ saleNumber: 5, saleId: "abcdef12" }, "en"),
    "Sale #005"
  );

  assert.equal(
    formatReservationInstallmentLabel(
      { reservationNumber: 2, reservationId: "99887766", installmentNumber: 1, totalInstallments: 2 },
      "en"
    ),
    "Reservation #002 — Installment 1/2"
  );
  assert.equal(
    formatReservationInstallmentLabel(
      { reservationNumber: 2, reservationId: "99887766", installmentNumber: 2, totalInstallments: 2 },
      "pt-BR"
    ),
    "Reserva #002 — Parcela 2/2"
  );

  assert.equal(
    formatSalePaymentLabel(
      { saleNumber: 1, saleId: "abcdef12", paymentNumber: 1, expectedPayments: 3 },
      "en"
    ),
    "Sale #001 — Payment 1/3"
  );
  assert.equal(
    formatSalePaymentLabel(
      { saleNumber: 1, saleId: "abcdef12", paymentNumber: 2, expectedPayments: 3 },
      "pt-BR"
    ),
    "Venda #001 — Pagamento 2/3"
  );

  assert.equal(
    formatReservationPaymentLabel(
      { reservationNumber: 2, reservationId: "99887766", paymentNumber: 1, expectedPayments: 3 },
      "en"
    ),
    "Reservation #002 — Payment 1/3"
  );
  assert.equal(
    formatReservationPaymentLabel(
      { reservationNumber: 2, reservationId: "99887766", paymentNumber: 3, expectedPayments: 3 },
      "pt-BR"
    ),
    "Reserva #002 — Pagamento 3/3"
  );
});

test("company identification formatting prioritizes CNPJ over CPF and appends optional valid CTF", () => {
  assert.equal(isValidCtfNumber("1234567"), true);
  assert.equal(isValidCtfNumber("12.345-67/8"), true);
  assert.equal(isValidCtfNumber("0000"), false);
  assert.equal(isValidCtfNumber("abc-1234"), false);
  assert.equal(isValidCtfNumber("  "), false);

  assert.equal(
    formatCompanyPrimaryDocument({ cnpj: "11222333000181", cpf: "52998224725" }),
    "CNPJ: 11.222.333/0001-81"
  );
  assert.equal(
    formatCompanyPrimaryDocument({ cnpj: null, cpf: "52998224725", taxIdentifier: "52998224725" }),
    "CPF: 529.982.247-25"
  );
  assert.equal(
    formatCompanyPrimaryDocument({ cnpj: null, cpf: null, taxIdentifier: null }),
    null
  );

  assert.equal(
    formatCompanyPdfIdentificationLine({
      cnpj: "11222333000181",
      cpf: "52998224725",
      ctfNumber: "1234567-8",
    }),
    "CNPJ: 11.222.333/0001-81 · CTF: 1234567-8"
  );
  assert.equal(
    formatCompanyPdfIdentificationLine({
      cnpj: null,
      cpf: "52998224725",
      ctfNumber: null,
    }),
    "CPF: 529.982.247-25"
  );
  assert.equal(
    formatCompanyPdfIdentificationLine({
      cnpj: null,
      cpf: null,
      taxIdentifier: null,
      ctfNumber: "invalid",
    }),
    null
  );
});

test("company profile validation helpers validate CPF, CNPJ, phone/WhatsApp, email, CEP, and state", () => {
  assert.equal(isValidCnpj("11.222.333/0001-81"), true);
  assert.equal(isValidCnpj("45997418000153"), true);
  assert.equal(isValidCnpj("11.222.333/0001-00"), false);
  assert.equal(isValidCnpj("11111111111111"), false);
  assert.equal(isValidCnpj("52998224725"), false);

  assert.equal(isValidCpf("529.982.247-25"), true);
  assert.equal(isValidCpf("98765432100"), true);
  assert.equal(isValidCpf("529.982.247-24"), false);
  assert.equal(isValidCpf("11111111111"), false);
  assert.equal(isValidCpf("11222333000181"), false);

  assert.equal(isValidPhone("1133334444"), true);
  assert.equal(isValidPhone("(11) 99999-8888"), true);
  assert.equal(isValidPhone("+55 (11) 98765-4321"), true);
  assert.equal(isValidPhone("12345"), false);
  assert.equal(isValidPhone("(11) 99999-ABCD"), false);
  assert.equal(isValidPhone("1234567890123456"), false);

  assert.equal(isValidEmail("contato@empresa.com.br"), true);
  assert.equal(isValidEmail("not-an-email"), false);
  assert.equal(isValidEmail("  "), false);

  assert.equal(isValidPostalCode("01310-100"), true);
  assert.equal(isValidPostalCode("01310100"), true);
  assert.equal(isValidPostalCode("12345"), false);

  assert.equal(isValidStateCode("SP"), true);
  assert.equal(isValidStateCode("rj"), true);
  assert.equal(isValidStateCode("SAO"), false);
  assert.equal(isValidStateCode("1A"), false);
});
