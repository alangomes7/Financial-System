import assert from "node:assert/strict";
import test from "node:test";
import {
  getApiBaseUrl,
  getDesktopApiToken,
  isDesktopMode,
  isTauriRuntime,
  setDesktopRuntimeConfig,
} from "../src/lib/desktop-runtime.ts";
import {
  cleanAddressDto,
  formatCep,
  formatCpf,
  formatCnpj,
  formatCurrency,
  formatFileSize,
  formatPhone,
  formatTaxId,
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
