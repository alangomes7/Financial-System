import assert from "node:assert/strict";
import test from "node:test";
import {
  alignElements,
  clampElementToBounds,
  computeSmartGuides,
  createCanvasElement,
  createDefaultFooterDesign,
  createDefaultHeaderDesign,
  distributeElements,
  duplicateElements,
  DYNAMIC_TOKENS,
  FOOTER_LAYOUT_PRESETS,
  groupElements,
  HEADER_LAYOUT_PRESETS,
  reorderLayer,
  resolvePreviewTokens,
  ungroupElements,
  validateDesign,
} from "../src/components/pdf-editor/canvas-engine.ts";

test("default v2 header and footer designs and presets are valid and stay inside canvas bounds", () => {
  const hdr = createDefaultHeaderDesign("A4", "PORTRAIT");
  const ftr = createDefaultFooterDesign("A4", "PORTRAIT");
  assert.equal(hdr.version, 2);
  assert.equal(ftr.version, 2);
  assert.equal(validateDesign(hdr, hdr.width, hdr.height).length, 0);
  assert.equal(validateDesign(ftr, ftr.width, ftr.height).length, 0);

  assert.ok(HEADER_LAYOUT_PRESETS.length >= 5);
  for (const preset of HEADER_LAYOUT_PRESETS) {
    const d = preset.build("A4", "PORTRAIT");
    assert.equal(d.version, 2);
    assert.equal(validateDesign(d, d.width, d.height).filter((w) => w.severity === "error").length, 0);
  }
  assert.ok(FOOTER_LAYOUT_PRESETS.length >= 2);
});

test("resolvePreviewTokens resolves company, document, and page tokens line-by-line", () => {
  const company = {
    name: "Aviário Aurora",
    legalName: "Aurora Agro Ltda",
    cnpj: "11222333000181",
    email: "contato@aurora.com.br",
    phone: "",
    whatsapp: "11999998888",
    website: "https://aurora.com.br",
    address: {
      street: "Av. Paulista",
      number: "100",
      neighborhood: "Bela Vista",
      city: "São Paulo",
      state: "SP",
      postalCode: "01310100",
    },
  };

  assert.equal(
    resolvePreviewTokens("{{company.name}} · {{company.phone}}", company, 1, 2),
    "Aviário Aurora"
  );
  assert.equal(
    resolvePreviewTokens("{{company.legal_name}}\n{{company.website}}", company, 1, 2),
    "Aurora Agro Ltda\nhttps://aurora.com.br"
  );
  assert.equal(
    resolvePreviewTokens("Página {{page.number}} de {{page.total}}", company, 2, 5),
    "Página 2 de 5"
  );
  assert.equal(
    resolvePreviewTokens(
      "{{company.name}} · {{company.legalName}} · {{company.taxIdentifier}} · {{company.unknown_field}}",
      { name: "SOLVTECH", legalName: "SOLVTECH LTDA", cnpj: "11222333000181" },
      1,
      1
    ),
    "SOLVTECH · SOLVTECH LTDA · CNPJ: 11.222.333/0001-81"
  );
  // Missing / null company values never leave raw {{...}} syntax
  const minimalResolved = resolvePreviewTokens(
    "{{company.name}} · {{company.website}} · {{company.phone}} · {{company.address}} · {{unclosed",
    { name: "SOLVTECH" },
    1,
    1
  );
  assert.equal(minimalResolved, "SOLVTECH");
  assert.equal(/\{\{|}}/.test(minimalResolved), false);
  assert.equal(
    /\{\{|}}/.test(
      resolvePreviewTokens(
        "{{company.name}} | {{company.email}} | {{company.address}}",
        null,
        1,
        1
      )
    ),
    false
  );
  assert.ok(DYNAMIC_TOKENS.some((t) => t.token === "{{company.name}}"));
});

test("canvas engine supports clamping, smart guides, align, distribute, group, layer order, and duplicate", () => {
  const e1 = createCanvasElement("TEXT", 523, 92, 1, { id: "e1", x: 10, y: 10, width: 60, height: 20 });
  const e2 = createCanvasElement("RECTANGLE", 523, 92, 2, { id: "e2", x: 120, y: 30, width: 60, height: 20 });
  const e3 = createCanvasElement("CIRCLE", 523, 92, 3, { id: "e3", x: 310, y: 10, width: 40, height: 20 });

  // Clamping keeps elements inside canvas bounds
  const clamped = clampElementToBounds({ ...e1, x: 500, y: -15, width: 80, height: 30 }, 523, 92);
  assert.equal(clamped.y, 0);
  assert.equal(clamped.x + clamped.width, 523);

  // Smart guides snap to sibling edge
  const snap = computeSmartGuides({ x: 122, y: 50, width: 60, height: 20 }, [e2], 523, 92, 4);
  assert.equal(snap.snappedX, 120);
  assert.ok(snap.guides.some((g) => g.axis === "x" && g.position === 120));

  // Alignment
  const aligned = alignElements([e1, e2, e3], ["e1", "e2"], "top", 523, 92);
  assert.equal(aligned.find((e) => e.id === "e2").y, 10);

  // Distribution
  const dist = distributeElements([e1, e2, e3], ["e1", "e2", "e3"], "horizontal");
  const d1 = dist.find((e) => e.id === "e1");
  const d2 = dist.find((e) => e.id === "e2");
  const d3 = dist.find((e) => e.id === "e3");
  const gap1 = d2.x - (d1.x + d1.width);
  const gap2 = d3.x - (d2.x + d2.width);
  assert.ok(Math.abs(gap1 - gap2) <= 0.2);

  // Grouping / Ungrouping
  const grouped = groupElements([e1, e2, e3], ["e1", "e2"]);
  assert.ok(grouped.find((e) => e.id === "e1").groupId);
  assert.equal(
    grouped.find((e) => e.id === "e1").groupId,
    grouped.find((e) => e.id === "e2").groupId
  );
  const ungrouped = ungroupElements(grouped, ["e1"]);
  assert.equal(ungrouped.find((e) => e.id === "e1").groupId, null);
  assert.equal(ungrouped.find((e) => e.id === "e2").groupId, null);

  // Layer ordering
  const reordered = reorderLayer([e1, e2, e3], ["e1"], "front");
  assert.ok(
    reordered.find((e) => e.id === "e1").zIndex > reordered.find((e) => e.id === "e3").zIndex
  );

  // Duplication
  const dup = duplicateElements([e1, e2, e3], ["e1"], 523, 92);
  assert.equal(dup.elements.length, 4);
  assert.equal(dup.newIds.length, 1);

  // Validation detects overflow and missing asset
  const badDoc = {
    version: 2,
    width: 523,
    height: 92,
    elements: [
      { ...e1, x: 500, width: 60 },
      createCanvasElement("IMAGE", 523, 92, 4, { id: "img-missing", assetId: "missing-id" }),
    ],
  };
  const warns = validateDesign(badDoc, 523, 92, new Set(["other-id"]));
  assert.ok(warns.some((w) => w.severity === "error" && w.elementId === "e1"));
  assert.ok(warns.some((w) => w.severity === "warning" && w.elementId === "img-missing"));
});
