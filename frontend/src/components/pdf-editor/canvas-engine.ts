import type {
  CompanyResponse,
  PdfCanvasElement,
  PdfDesignDocument,
  PdfElementType,
  PdfPageOrientation,
  PdfPageSize,
} from "@/types/api";

export const PT_TO_PX = 96 / 72;

export const PAGE_DIMENSIONS_PT: Record<PdfPageSize, { width: number; height: number; label: string }> = {
  A4: { width: 595.28, height: 841.89, label: "A4 (210 × 297 mm)" },
  LETTER: { width: 612, height: 792, label: "Letter (8.5 × 11 in)" },
  LEGAL: { width: 612, height: 1008, label: "Legal (8.5 × 14 in)" },
};

export const DEFAULT_MARGIN_H = 36;
export const DEFAULT_MARGIN_V = 28;

export interface PdfDynamicToken {
  token: string;
  label: string;
  group: "company" | "document" | "page";
  sample: string;
}

export const DYNAMIC_TOKENS: PdfDynamicToken[] = [
  { token: "{{company.name}}", label: "Business Name", group: "company", sample: "Empresa Modelo" },
  { token: "{{company.legal_name}}", label: "Legal Name", group: "company", sample: "Empresa Modelo Ltda" },
  { token: "{{company.tax_identifier}}", label: "CPF / CNPJ", group: "company", sample: "CNPJ: 11.222.333/0001-81" },
  { token: "{{company.cnpj}}", label: "CNPJ", group: "company", sample: "11.222.333/0001-81" },
  { token: "{{company.cpf}}", label: "CPF", group: "company", sample: "529.982.247-25" },
  { token: "{{company.email}}", label: "Email", group: "company", sample: "contato@empresa.com.br" },
  { token: "{{company.phone}}", label: "Phone", group: "company", sample: "(11) 3333-4444" },
  { token: "{{company.whatsapp}}", label: "WhatsApp", group: "company", sample: "(11) 99999-8888" },
  { token: "{{company.website}}", label: "Website", group: "company", sample: "https://empresa.com.br" },
  { token: "{{company.address}}", label: "Full Address", group: "company", sample: "Av. Paulista, 100 - São Paulo/SP" },
  { token: "{{company.city}}", label: "City", group: "company", sample: "São Paulo" },
  { token: "{{company.state}}", label: "State", group: "company", sample: "SP" },
  { token: "{{company.postal_code}}", label: "ZIP / CEP", group: "company", sample: "01310-100" },
  { token: "{{company.additional_information}}", label: "Additional Info", group: "company", sample: "Info adicional" },
  { token: "{{document.title}}", label: "Doc Title", group: "document", sample: "Comprovante de Venda" },
  { token: "{{document.subtitle}}", label: "Doc Subtitle", group: "document", sample: "Documento #001" },
  { token: "{{document.date}}", label: "Issue Date", group: "document", sample: "21/12/2026 17:00" },
  { token: "{{page.number}}", label: "Page #", group: "page", sample: "1" },
  { token: "{{page.total}}", label: "Total Pages", group: "page", sample: "2" },
];

export interface SmartGuide {
  axis: "x" | "y";
  position: number;
  label?: string;
}

export interface DesignWarning {
  severity: "error" | "warning";
  elementId?: string;
  message: string;
}

export type AlignDirection = "left" | "centerX" | "right" | "top" | "centerY" | "bottom";
export type LayerAction = "front" | "forward" | "backward" | "back";

export function uid(prefix = "el"): string {
  return `${prefix}-${Math.random().toString(36).slice(2, 9)}`;
}

export function cloneDeep<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
}

export function roundPt(n: number): number {
  return Math.round(n * 10) / 10;
}

export function getPageDimensions(
  pageSize: PdfPageSize = "A4",
  orientation: PdfPageOrientation = "PORTRAIT"
): { width: number; height: number } {
  const base = PAGE_DIMENSIONS_PT[pageSize] ?? PAGE_DIMENSIONS_PT.A4;
  return orientation === "LANDSCAPE"
    ? { width: base.height, height: base.width }
    : { width: base.width, height: base.height };
}

export function getPrintableWidth(
  pageSize: PdfPageSize = "A4",
  orientation: PdfPageOrientation = "PORTRAIT",
  marginLeft = DEFAULT_MARGIN_H,
  marginRight = DEFAULT_MARGIN_H
): number {
  const page = getPageDimensions(pageSize, orientation);
  return Math.max(200, Math.floor(page.width - marginLeft - marginRight));
}

function onlyDigitsStr(raw?: string | null): string {
  return raw ? raw.replace(/\D/g, "") : "";
}

function formatCnpjStr(raw?: string | null): string {
  const d = onlyDigitsStr(raw);
  if (d.length !== 14) return raw?.trim() || "";
  return `${d.slice(0, 2)}.${d.slice(2, 5)}.${d.slice(5, 8)}/${d.slice(8, 12)}-${d.slice(12, 14)}`;
}

function formatCpfStr(raw?: string | null): string {
  const d = onlyDigitsStr(raw);
  if (d.length !== 11) return raw?.trim() || "";
  return `${d.slice(0, 3)}.${d.slice(3, 6)}.${d.slice(6, 9)}-${d.slice(9, 11)}`;
}

function formatPhoneStr(raw?: string | null): string {
  const d = onlyDigitsStr(raw);
  if (d.length === 11) return `(${d.slice(0, 2)}) ${d.slice(2, 7)}-${d.slice(7)}`;
  if (d.length === 10) return `(${d.slice(0, 2)}) ${d.slice(2, 6)}-${d.slice(6)}`;
  if (d.length === 13 && d.startsWith("55")) {
    return `+55 (${d.slice(2, 4)}) ${d.slice(4, 9)}-${d.slice(9)}`;
  }
  return raw?.trim() || "";
}

function formatAddressStr(company?: CompanyResponse | null): string {
  const a = company?.address;
  if (!a) return "";
  const street = [a.street, a.number].filter(Boolean).join(", ");
  const cityState = [a.city, a.state].filter(Boolean).join("/");
  return [street, a.complement, a.neighborhood, cityState, a.postalCode]
    .filter((v) => Boolean(v && v.trim()))
    .join(" · ");
}

export function resolvePreviewTokens(
  template: string | null | undefined,
  company: CompanyResponse | null | undefined,
  pageNumber = 1,
  pageTotal = 2,
  docTitle = "Documento de Exemplo",
  docSubtitle = "Pré-visualização #001"
): string {
  if (!template) return "";
  const cnpj = company?.cnpj
    ? formatCnpjStr(company.cnpj)
    : onlyDigitsStr(company?.taxIdentifier).length === 14
      ? formatCnpjStr(company?.taxIdentifier)
      : "";
  const cpf = company?.cpf
    ? formatCpfStr(company.cpf)
    : !company?.cnpj && onlyDigitsStr(company?.taxIdentifier).length === 11
      ? formatCpfStr(company?.taxIdentifier)
      : "";
  const taxParts: string[] = [];
  if (cnpj) {
    taxParts.push(`CNPJ: ${cnpj}`);
    if (company?.ctfNumber) taxParts.push(`CTF: ${company.ctfNumber.trim()}`);
  } else if (cpf) {
    taxParts.push(`CPF: ${cpf}`);
  }

  const putAliases = (target: Record<string, string>, snakeKey: string, val: string) => {
    const lower = snakeKey.toLowerCase();
    target[lower] = val;
    const camel = lower.replace(/_([a-z])/g, (_m, ch: string) => ch.toUpperCase());
    target[camel] = val;
    target[camel.toLowerCase()] = val;
  };

  const formattedDate = new Date().toLocaleString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });

  const map: Record<string, string> = {};
  putAliases(map, "company.name", company?.name?.trim() || "");
  putAliases(map, "company.legal_name", company?.legalName?.trim() || "");
  putAliases(map, "company.tax_identifier", taxParts.join(" · "));
  putAliases(map, "company.cnpj", cnpj);
  putAliases(map, "company.cpf", cpf);
  putAliases(map, "company.ctf_number", company?.ctfNumber?.trim() || "");
  map["company.ctf"] = company?.ctfNumber?.trim() || "";
  putAliases(map, "company.email", company?.email?.trim() || "");
  putAliases(map, "company.phone", formatPhoneStr(company?.phone));
  putAliases(map, "company.whatsapp", formatPhoneStr(company?.whatsapp));
  putAliases(map, "company.website", company?.website?.trim() || "");
  putAliases(map, "company.address", formatAddressStr(company));
  putAliases(map, "company.street", company?.address?.street?.trim() || "");
  putAliases(map, "company.number", company?.address?.number?.trim() || "");
  putAliases(map, "company.complement", company?.address?.complement?.trim() || "");
  putAliases(map, "company.neighborhood", company?.address?.neighborhood?.trim() || "");
  putAliases(map, "company.city", company?.address?.city?.trim() || "");
  putAliases(map, "company.state", company?.address?.state?.trim() || "");
  putAliases(map, "company.postal_code", company?.address?.postalCode?.trim() || "");
  map["company.cep"] = company?.address?.postalCode?.trim() || "";
  map["company.zip"] = company?.address?.postalCode?.trim() || "";
  putAliases(map, "company.additional_information", company?.additionalInformation?.trim() || "");
  map["company.additional_info"] = company?.additionalInformation?.trim() || "";
  putAliases(map, "document.title", docTitle);
  putAliases(map, "document.subtitle", docSubtitle);
  putAliases(map, "document.date", formattedDate);
  putAliases(map, "document.generated_at", formattedDate);
  putAliases(map, "page.number", String(pageNumber));
  putAliases(map, "page.total", String(pageTotal));

  const lookup = (rawKey: string): string => {
    const trimmed = rawKey.trim();
    if (!trimmed) return "";
    if (trimmed in map) return map[trimmed] ?? "";
    const lower = trimmed.toLowerCase();
    if (lower in map) return map[lower] ?? "";
    const snake = trimmed.replace(/([a-z0-9])([A-Z])/g, "$1_$2").toLowerCase();
    if (snake in map) return map[snake] ?? "";
    if (!lower.includes(".") && `company.${snake}` in map) {
      return map[`company.${snake}`] ?? "";
    }
    return "";
  };

  return template
    .replace(/\r\n/g, "\n")
    .replace(/\r/g, "\n")
    .split("\n")
    .map((line) =>
      line
        .replace(/\{\{\s*([^{}]*?)\s*}}/g, (_m, key: string) => lookup(key))
        .replace(/\{\{\s*[a-zA-Z0-9_.]*/g, "")
        .replace(/\{\{|}}/g, "")
        .replace(/(?:\s*[·|]\s*){2,}/g, " · ")
        .replace(/^\s*[·\-|]+\s*/, "")
        .replace(/\s*[·\-|]+\s*$/, "")
        .replace(/ {2,}/g, " ")
        .trim()
    )
    .filter((line) => line.length > 0)
    .join("\n")
    .trim();
}

export function clampElementToBounds(
  el: PdfCanvasElement,
  canvasWidth: number,
  canvasHeight: number
): PdfCanvasElement {
  const width = roundPt(Math.max(4, Math.min(el.width, canvasWidth)));
  const height = roundPt(Math.max(2, Math.min(el.height, canvasHeight)));
  const x = roundPt(Math.max(0, Math.min(el.x, canvasWidth - width)));
  const y = roundPt(Math.max(0, Math.min(el.y, canvasHeight - height)));
  return { ...el, x, y, width, height };
}

export function computeSmartGuides(
  moving: { x: number; y: number; width: number; height: number },
  siblings: Array<{ x: number; y: number; width: number; height: number }>,
  canvasWidth: number,
  canvasHeight: number,
  thresholdPt = 4
): { snappedX: number; snappedY: number; guides: SmartGuide[] } {
  const guides: SmartGuide[] = [];
  let bestDx = thresholdPt + 0.01;
  let bestDy = thresholdPt + 0.01;
  let snappedX = moving.x;
  let snappedY = moving.y;
  let chosenXGuide: SmartGuide | null = null;
  let chosenYGuide: SmartGuide | null = null;

  const xTargets: Array<{ value: number; label?: string }> = [
    { value: 0, label: "Left" },
    { value: canvasWidth / 2, label: "Center" },
    { value: canvasWidth, label: "Right" },
  ];
  const yTargets: Array<{ value: number; label?: string }> = [
    { value: 0, label: "Top" },
    { value: canvasHeight / 2, label: "Middle" },
    { value: canvasHeight, label: "Bottom" },
  ];

  for (const s of siblings) {
    xTargets.push({ value: s.x }, { value: s.x + s.width / 2 }, { value: s.x + s.width });
    yTargets.push({ value: s.y }, { value: s.y + s.height / 2 }, { value: s.y + s.height });
  }

  const movingXAnchors = [
    { offset: 0, value: moving.x },
    { offset: moving.width / 2, value: moving.x + moving.width / 2 },
    { offset: moving.width, value: moving.x + moving.width },
  ];
  const movingYAnchors = [
    { offset: 0, value: moving.y },
    { offset: moving.height / 2, value: moving.y + moving.height / 2 },
    { offset: moving.height, value: moving.y + moving.height },
  ];

  for (const target of xTargets) {
    for (const anchor of movingXAnchors) {
      const diff = Math.abs(anchor.value - target.value);
      if (diff <= thresholdPt && diff < bestDx) {
        bestDx = diff;
        snappedX = target.value - anchor.offset;
        chosenXGuide = { axis: "x", position: target.value, label: target.label };
      }
    }
  }
  for (const target of yTargets) {
    for (const anchor of movingYAnchors) {
      const diff = Math.abs(anchor.value - target.value);
      if (diff <= thresholdPt && diff < bestDy) {
        bestDy = diff;
        snappedY = target.value - anchor.offset;
        chosenYGuide = { axis: "y", position: target.value, label: target.label };
      }
    }
  }

  if (chosenXGuide) guides.push(chosenXGuide);
  if (chosenYGuide) guides.push(chosenYGuide);

  return { snappedX: roundPt(snappedX), snappedY: roundPt(snappedY), guides };
}

export function alignElements(
  elements: PdfCanvasElement[],
  selectedIds: string[],
  direction: AlignDirection,
  canvasWidth: number,
  canvasHeight: number
): PdfCanvasElement[] {
  const selected = elements.filter((el) => selectedIds.includes(el.id));
  if (selected.length === 0) return elements;

  const useCanvas = selected.length === 1;
  const minX = useCanvas ? 0 : Math.min(...selected.map((e) => e.x));
  const maxX = useCanvas ? canvasWidth : Math.max(...selected.map((e) => e.x + e.width));
  const minY = useCanvas ? 0 : Math.min(...selected.map((e) => e.y));
  const maxY = useCanvas ? canvasHeight : Math.max(...selected.map((e) => e.y + e.height));
  const midX = (minX + maxX) / 2;
  const midY = (minY + maxY) / 2;

  return elements.map((el) => {
    if (!selectedIds.includes(el.id) || el.locked) return el;
    let next = el;
    switch (direction) {
      case "left":
        next = { ...el, x: minX };
        break;
      case "centerX":
        next = { ...el, x: midX - el.width / 2 };
        break;
      case "right":
        next = { ...el, x: maxX - el.width };
        break;
      case "top":
        next = { ...el, y: minY };
        break;
      case "centerY":
        next = { ...el, y: midY - el.height / 2 };
        break;
      case "bottom":
        next = { ...el, y: maxY - el.height };
        break;
    }
    return clampElementToBounds(next, canvasWidth, canvasHeight);
  });
}

export function distributeElements(
  elements: PdfCanvasElement[],
  selectedIds: string[],
  axis: "horizontal" | "vertical"
): PdfCanvasElement[] {
  const selected = elements
    .filter((el) => selectedIds.includes(el.id) && !el.locked)
    .sort((a, b) => (axis === "horizontal" ? a.x - b.x : a.y - b.y));
  if (selected.length < 3) return elements;

  const positions = new Map<string, { x: number; y: number }>();
  if (axis === "horizontal") {
    const start = selected[0].x;
    const end = selected[selected.length - 1].x + selected[selected.length - 1].width;
    const totalW = selected.reduce((sum, e) => sum + e.width, 0);
    const gap = (end - start - totalW) / (selected.length - 1);
    let cursor = start;
    for (const el of selected) {
      positions.set(el.id, { x: roundPt(cursor), y: el.y });
      cursor += el.width + gap;
    }
  } else {
    const start = selected[0].y;
    const end = selected[selected.length - 1].y + selected[selected.length - 1].height;
    const totalH = selected.reduce((sum, e) => sum + e.height, 0);
    const gap = (end - start - totalH) / (selected.length - 1);
    let cursor = start;
    for (const el of selected) {
      positions.set(el.id, { x: el.x, y: roundPt(cursor) });
      cursor += el.height + gap;
    }
  }

  return elements.map((el) => {
    const pos = positions.get(el.id);
    return pos ? { ...el, x: pos.x, y: pos.y } : el;
  });
}

export function normalizeZIndexes(elements: PdfCanvasElement[]): PdfCanvasElement[] {
  return elements.map((el, idx) => ({ ...el, zIndex: idx + 1 }));
}

export function reorderLayer(
  elements: PdfCanvasElement[],
  selectedIds: string[],
  action: LayerAction
): PdfCanvasElement[] {
  const sorted = [...elements].sort((a, b) => (a.zIndex ?? 0) - (b.zIndex ?? 0));
  const isSel = (el: PdfCanvasElement) => selectedIds.includes(el.id);

  let next = sorted;
  if (action === "front") {
    next = [...sorted.filter((e) => !isSel(e)), ...sorted.filter(isSel)];
  } else if (action === "back") {
    next = [...sorted.filter(isSel), ...sorted.filter((e) => !isSel(e))];
  } else if (action === "forward") {
    next = [...sorted];
    for (let i = next.length - 2; i >= 0; i--) {
      if (isSel(next[i]) && !isSel(next[i + 1])) {
        const tmp = next[i];
        next[i] = next[i + 1];
        next[i + 1] = tmp;
      }
    }
  } else if (action === "backward") {
    next = [...sorted];
    for (let i = 1; i < next.length; i++) {
      if (isSel(next[i]) && !isSel(next[i - 1])) {
        const tmp = next[i];
        next[i] = next[i - 1];
        next[i - 1] = tmp;
      }
    }
  }

  return normalizeZIndexes(next);
}

export function groupElements(
  elements: PdfCanvasElement[],
  selectedIds: string[]
): PdfCanvasElement[] {
  if (selectedIds.length < 2) return elements;
  const groupId = uid("grp");
  return elements.map((el) => (selectedIds.includes(el.id) ? { ...el, groupId } : el));
}

export function ungroupElements(
  elements: PdfCanvasElement[],
  selectedIds: string[]
): PdfCanvasElement[] {
  const targetGroups = new Set(
    elements
      .filter((el) => selectedIds.includes(el.id) && el.groupId)
      .map((el) => el.groupId as string)
  );
  if (targetGroups.size === 0) return elements;
  return elements.map((el) =>
    el.groupId && targetGroups.has(el.groupId) ? { ...el, groupId: null } : el
  );
}

export function duplicateElements(
  elements: PdfCanvasElement[],
  selectedIds: string[],
  canvasWidth: number,
  canvasHeight: number
): { elements: PdfCanvasElement[]; newIds: string[] } {
  const maxZ = elements.reduce((m, e) => Math.max(m, e.zIndex ?? 0), 0);
  const copies: PdfCanvasElement[] = [];
  const newIds: string[] = [];
  const groupMap = new Map<string, string>();

  elements
    .filter((el) => selectedIds.includes(el.id))
    .forEach((el, idx) => {
      const id = uid(el.type.toLowerCase());
      let nextGroup: string | null = null;
      if (el.groupId) {
        if (!groupMap.has(el.groupId)) groupMap.set(el.groupId, uid("grp"));
        nextGroup = groupMap.get(el.groupId) ?? null;
      }
      const copy = clampElementToBounds(
        {
          ...cloneDeep(el),
          id,
          name: el.name ? `${el.name} Copy` : el.type,
          x: el.x + 8,
          y: el.y + 8,
          zIndex: maxZ + idx + 1,
          locked: false,
          groupId: nextGroup,
        },
        canvasWidth,
        canvasHeight
      );
      copies.push(copy);
      newIds.push(id);
    });

  return { elements: [...elements, ...copies], newIds };
}

export function validateDesign(
  doc: PdfDesignDocument,
  canvasWidth: number,
  canvasHeight: number,
  availableAssetIds?: Set<string>
): DesignWarning[] {
  const warnings: DesignWarning[] = [];
  if ((doc.elements?.length ?? 0) > 150) {
    warnings.push({
      severity: "error",
      message: "Maximum 150 elements per header or footer.",
    });
  }
  for (const el of doc.elements ?? []) {
    if (el.x < -0.5 || el.y < -0.5 || el.x + el.width > canvasWidth + 1 || el.y + el.height > canvasHeight + 1) {
      warnings.push({
        severity: "error",
        elementId: el.id,
        message: `"${el.name || el.type}" exceeds canvas boundaries.`,
      });
    }
    if (el.type === "IMAGE" && el.assetId && availableAssetIds && !availableAssetIds.has(el.assetId)) {
      warnings.push({
        severity: "warning",
        elementId: el.id,
        message: `"${el.name || "Image"}" references an unavailable asset.`,
      });
    }
    if (el.type === "TEXT" && (!el.content || !el.content.trim())) {
      warnings.push({
        severity: "warning",
        elementId: el.id,
        message: `"${el.name || "Text"}" is empty.`,
      });
    }
  }
  return warnings;
}

export function createCanvasElement(
  type: PdfElementType,
  canvasWidth: number,
  canvasHeight: number,
  zIndex: number,
  overrides: Partial<PdfCanvasElement> = {}
): PdfCanvasElement {
  const id = uid(type.toLowerCase());
  const base: PdfCanvasElement = {
    id,
    type,
    name: type.charAt(0) + type.slice(1).toLowerCase(),
    x: 16,
    y: Math.max(4, Math.round(canvasHeight / 2 - 12)),
    width: 140,
    height: 22,
    rotation: 0,
    zIndex,
    opacity: 1,
    locked: false,
    visible: true,
    groupId: null,
  };

  let created: PdfCanvasElement;
  switch (type) {
    case "TEXT":
      created = {
        ...base,
        name: "Text",
        width: Math.min(200, canvasWidth - 32),
        height: 22,
        content: "Custom text",
        fontFamily: "HELVETICA",
        fontSize: 10,
        bold: false,
        italic: false,
        underline: false,
        textAlign: "LEFT",
        verticalAlign: "MIDDLE",
        textColor: "#0F172A",
        lineHeight: 1.25,
        letterSpacing: 0,
      };
      break;
    case "LOGO":
      created = {
        ...base,
        name: "Company Logo",
        x: 12,
        y: Math.max(4, Math.round(canvasHeight / 2 - 24)),
        width: 72,
        height: Math.min(48, canvasHeight - 8),
        preserveAspectRatio: true,
        objectFit: "CONTAIN",
        cropX: 0,
        cropY: 0,
        cropWidth: 1,
        cropHeight: 1,
      };
      break;
    case "IMAGE":
      created = {
        ...base,
        name: "Image",
        x: Math.round(canvasWidth / 2 - 32),
        y: Math.max(4, Math.round(canvasHeight / 2 - 24)),
        width: 64,
        height: Math.min(48, canvasHeight - 8),
        preserveAspectRatio: true,
        objectFit: "CONTAIN",
        cropX: 0,
        cropY: 0,
        cropWidth: 1,
        cropHeight: 1,
      };
      break;
    case "RECTANGLE":
      created = {
        ...base,
        name: "Rectangle",
        x: 20,
        y: 8,
        width: Math.min(140, canvasWidth - 40),
        height: Math.min(44, Math.max(14, canvasHeight - 16)),
        backgroundColor: "#EEF2FF",
        borderColor: "#6366F1",
        borderWidth: 1,
        borderStyle: "SOLID",
        borderRadius: 4,
      };
      break;
    case "CIRCLE":
      created = {
        ...base,
        name: "Circle",
        x: Math.round(canvasWidth / 2 - 20),
        y: Math.max(4, Math.round(canvasHeight / 2 - 20)),
        width: Math.min(40, canvasHeight - 8),
        height: Math.min(40, canvasHeight - 8),
        backgroundColor: "#6366F1",
        borderColor: "#312E81",
        borderWidth: 0,
        borderStyle: "SOLID",
      };
      break;
    case "LINE":
      created = {
        ...base,
        name: "Line",
        x: 12,
        y: Math.max(4, Math.round(canvasHeight / 2 - 2)),
        width: Math.min(260, canvasWidth - 24),
        height: 4,
        lineDirection: "HORIZONTAL",
        strokeColor: "#CBD5E1",
        strokeWidth: 1.5,
        strokeStyle: "SOLID",
      };
      break;
  }

  return clampElementToBounds({ ...created, ...overrides }, canvasWidth, canvasHeight);
}

function makeTextEl(
  id: string,
  name: string,
  x: number,
  y: number,
  width: number,
  height: number,
  zIndex: number,
  content: string,
  opts: Partial<PdfCanvasElement> = {}
): PdfCanvasElement {
  return {
    id,
    type: "TEXT",
    name,
    x,
    y,
    width,
    height,
    rotation: 0,
    zIndex,
    opacity: 1,
    locked: false,
    visible: true,
    content,
    fontFamily: "HELVETICA",
    fontSize: 9,
    bold: false,
    italic: false,
    underline: false,
    textAlign: "LEFT",
    verticalAlign: "MIDDLE",
    textColor: "#0F172A",
    lineHeight: 1.25,
    letterSpacing: 0,
    ...opts,
  };
}

export function createDefaultHeaderDesign(
  pageSize: PdfPageSize = "A4",
  orientation: PdfPageOrientation = "PORTRAIT"
): PdfDesignDocument {
  const w = getPrintableWidth(pageSize, orientation);
  const rightW = Math.round(w * 0.32);
  const leftW = w - 90 - rightW - 22;
  return {
    version: 2,
    width: w,
    height: 92,
    marginTop: DEFAULT_MARGIN_V,
    marginRight: DEFAULT_MARGIN_H,
    marginBottom: DEFAULT_MARGIN_V,
    marginLeft: DEFAULT_MARGIN_H,
    backgroundColor: "#312E81",
    backgroundOpacity: 1,
    borderTopWidth: 0,
    borderBottomColor: "#4F46E5",
    borderBottomWidth: 2.5,
    showGrid: false,
    gridSize: 4,
    elements: [
      {
        id: "hdr-logo",
        type: "LOGO",
        name: "Company Logo",
        x: 12,
        y: 18,
        width: 68,
        height: 54,
        rotation: 0,
        zIndex: 1,
        opacity: 1,
        locked: false,
        visible: true,
        preserveAspectRatio: true,
        objectFit: "CONTAIN",
        cropX: 0,
        cropY: 0,
        cropWidth: 1,
        cropHeight: 1,
      },
      makeTextEl("hdr-company-name", "Company Name", 90, 14, leftW, 20, 2, "{{company.name}}", {
        fontSize: 13.5,
        bold: true,
        textColor: "#FFFFFF",
      }),
      makeTextEl("hdr-tax", "CPF / CNPJ", 90, 34, leftW, 14, 3, "{{company.tax_identifier}}", {
        fontSize: 8,
        textColor: "#CBD5E1",
      }),
      makeTextEl("hdr-contact", "Contact Info", 90, 48, leftW, 14, 4, "{{company.email}} · {{company.phone}}", {
        fontSize: 8,
        textColor: "#CBD5E1",
      }),
      makeTextEl("hdr-address", "Address", 90, 62, leftW, 16, 5, "{{company.address}}", {
        fontSize: 7.5,
        textColor: "#CBD5E1",
      }),
      makeTextEl("hdr-doc-title", "Document Title", w - rightW - 14, 16, rightW, 22, 6, "{{document.title}}", {
        fontSize: 13.5,
        bold: true,
        textAlign: "RIGHT",
        textColor: "#FFFFFF",
      }),
      makeTextEl("hdr-doc-subtitle", "Document Subtitle", w - rightW - 14, 40, rightW, 15, 7, "{{document.subtitle}}", {
        fontSize: 8.5,
        textAlign: "RIGHT",
        textColor: "#E2E8F0",
      }),
      makeTextEl("hdr-doc-date", "Issue Date", w - rightW - 14, 56, rightW, 14, 8, "Emitido em: {{document.date}}", {
        fontSize: 7.5,
        textAlign: "RIGHT",
        textColor: "#CBD5E1",
      }),
    ],
  };
}

export function createDefaultFooterDesign(
  pageSize: PdfPageSize = "A4",
  orientation: PdfPageOrientation = "PORTRAIT"
): PdfDesignDocument {
  const w = getPrintableWidth(pageSize, orientation);
  return {
    version: 2,
    width: w,
    height: 32,
    marginTop: DEFAULT_MARGIN_V,
    marginRight: DEFAULT_MARGIN_H,
    marginBottom: DEFAULT_MARGIN_V,
    marginLeft: DEFAULT_MARGIN_H,
    backgroundColor: "#FFFFFF",
    backgroundOpacity: 1,
    borderTopColor: "#CBD5E1",
    borderTopWidth: 0.75,
    borderBottomWidth: 0,
    showGrid: false,
    gridSize: 4,
    elements: [
      makeTextEl("ftr-left", "Company Footer", 4, 9, Math.round(w * 0.65), 16, 1, "{{company.name}} · {{company.website}}", {
        fontSize: 8,
        textColor: "#64748B",
      }),
      makeTextEl("ftr-right", "Page Numbering", Math.round(w * 0.68), 9, Math.round(w * 0.31), 16, 2, "Página {{page.number}} de {{page.total}}", {
        fontSize: 8,
        textAlign: "RIGHT",
        textColor: "#64748B",
      }),
    ],
  };
}

export interface PdfLayoutPreset {
  id: string;
  name: string;
  description: string;
  build: (pageSize: PdfPageSize, orientation: PdfPageOrientation) => PdfDesignDocument;
}

export const HEADER_LAYOUT_PRESETS: PdfLayoutPreset[] = [
  {
    id: "executive-indigo",
    name: "Executive Indigo",
    description: "Dark indigo banner with logo, company info, and document title.",
    build: createDefaultHeaderDesign,
  },
  {
    id: "minimal-modern",
    name: "Minimal Modern",
    description: "Clean white background with crisp divider and compact typography.",
    build: (ps, ori) => {
      const w = getPrintableWidth(ps, ori);
      return {
        version: 2,
        width: w,
        height: 76,
        marginTop: DEFAULT_MARGIN_V,
        marginRight: DEFAULT_MARGIN_H,
        marginBottom: DEFAULT_MARGIN_V,
        marginLeft: DEFAULT_MARGIN_H,
        backgroundColor: "#FFFFFF",
        backgroundOpacity: 1,
        borderTopWidth: 0,
        borderBottomColor: "#0F172A",
        borderBottomWidth: 1.5,
        showGrid: false,
        gridSize: 4,
        elements: [
          {
            id: uid("logo"),
            type: "LOGO",
            name: "Company Logo",
            x: 0,
            y: 12,
            width: 58,
            height: 46,
            zIndex: 1,
            opacity: 1,
            preserveAspectRatio: true,
            objectFit: "CONTAIN",
          },
          makeTextEl(uid("txt"), "Company Name", 68, 12, 260, 20, 2, "{{company.name}}", {
            fontSize: 13,
            bold: true,
          }),
          makeTextEl(uid("txt"), "Tax & Email", 68, 34, 260, 14, 3, "{{company.tax_identifier}}", {
            fontSize: 8,
            textColor: "#475569",
          }),
          makeTextEl(uid("txt"), "Contact", 68, 48, 260, 14, 4, "{{company.email}} · {{company.phone}}", {
            fontSize: 7.5,
            textColor: "#64748B",
          }),
          makeTextEl(uid("txt"), "Doc Title", w - 180, 16, 180, 20, 5, "{{document.title}}", {
            fontSize: 12,
            bold: true,
            textAlign: "RIGHT",
          }),
          makeTextEl(uid("txt"), "Date", w - 180, 38, 180, 14, 6, "{{document.subtitle}} · {{document.date}}", {
            fontSize: 7.5,
            textAlign: "RIGHT",
            textColor: "#64748B",
          }),
        ],
      };
    },
  },
  {
    id: "centered-classic",
    name: "Centered Classic",
    description: "Balanced centered emblem with serif company title.",
    build: (ps, ori) => {
      const w = getPrintableWidth(ps, ori);
      return {
        version: 2,
        width: w,
        height: 102,
        marginTop: DEFAULT_MARGIN_V,
        marginRight: DEFAULT_MARGIN_H,
        marginBottom: DEFAULT_MARGIN_V,
        marginLeft: DEFAULT_MARGIN_H,
        backgroundColor: "#FFFFFF",
        backgroundOpacity: 1,
        borderTopColor: "#0F172A",
        borderTopWidth: 2,
        borderBottomColor: "#CBD5E1",
        borderBottomWidth: 1,
        showGrid: false,
        gridSize: 4,
        elements: [
          {
            id: uid("logo"),
            type: "LOGO",
            name: "Company Logo",
            x: Math.round(w / 2 - 28),
            y: 8,
            width: 56,
            height: 36,
            zIndex: 1,
            opacity: 1,
            preserveAspectRatio: true,
            objectFit: "CONTAIN",
          },
          makeTextEl(uid("txt"), "Company Name", 24, 46, w - 48, 20, 2, "{{company.name}}", {
            fontFamily: "TIMES_ROMAN",
            fontSize: 14,
            bold: true,
            textAlign: "CENTER",
          }),
          makeTextEl(uid("txt"), "Company Details", 24, 66, w - 48, 14, 3, "{{company.tax_identifier}} · {{company.phone}} · {{company.email}}", {
            fontSize: 7.5,
            textAlign: "CENTER",
            textColor: "#475569",
          }),
          makeTextEl(uid("txt"), "Address", 24, 80, w - 48, 14, 4, "{{company.address}}", {
            fontSize: 7.5,
            textAlign: "CENTER",
            textColor: "#64748B",
          }),
        ],
      };
    },
  },
  {
    id: "accent-bar",
    name: "Clean Split + Accent Bar",
    description: "Vertical emerald accent strip beside crisp company branding.",
    build: (ps, ori) => {
      const w = getPrintableWidth(ps, ori);
      return {
        version: 2,
        width: w,
        height: 84,
        marginTop: DEFAULT_MARGIN_V,
        marginRight: DEFAULT_MARGIN_H,
        marginBottom: DEFAULT_MARGIN_V,
        marginLeft: DEFAULT_MARGIN_H,
        backgroundColor: "#F8FAFC",
        backgroundOpacity: 1,
        borderTopWidth: 0,
        borderBottomColor: "#E2E8F0",
        borderBottomWidth: 1,
        showGrid: false,
        gridSize: 4,
        elements: [
          {
            id: uid("rect"),
            type: "RECTANGLE",
            name: "Accent Strip",
            x: 0,
            y: 0,
            width: 6,
            height: 84,
            zIndex: 1,
            backgroundColor: "#059669",
            borderWidth: 0,
            borderRadius: 0,
          },
          {
            id: uid("logo"),
            type: "LOGO",
            name: "Company Logo",
            x: 16,
            y: 18,
            width: 58,
            height: 46,
            zIndex: 2,
            preserveAspectRatio: true,
            objectFit: "CONTAIN",
          },
          makeTextEl(uid("txt"), "Company Name", 84, 14, 240, 20, 3, "{{company.name}}", {
            fontSize: 13,
            bold: true,
            textColor: "#064E3B",
          }),
          makeTextEl(uid("txt"), "Tax & Website", 84, 34, 240, 14, 4, "{{company.tax_identifier}}", {
            fontSize: 8,
            textColor: "#334155",
          }),
          makeTextEl(uid("txt"), "Contact", 84, 49, 240, 14, 5, "{{company.whatsapp}} · {{company.email}}", {
            fontSize: 7.5,
            textColor: "#475569",
          }),
          makeTextEl(uid("txt"), "Doc Badge", w - 180, 18, 166, 22, 6, "{{document.title}}", {
            fontSize: 12,
            bold: true,
            textAlign: "RIGHT",
            textColor: "#065F46",
          }),
          makeTextEl(uid("txt"), "Subtitle", w - 180, 42, 166, 16, 7, "{{document.subtitle}}", {
            fontSize: 8.5,
            textAlign: "RIGHT",
            textColor: "#475569",
          }),
        ],
      };
    },
  },
  {
    id: "corporate-slate",
    name: "Corporate Slate",
    description: "Strong slate header bar with subtle decorative circle.",
    build: (ps, ori) => {
      const w = getPrintableWidth(ps, ori);
      return {
        version: 2,
        width: w,
        height: 88,
        marginTop: DEFAULT_MARGIN_V,
        marginRight: DEFAULT_MARGIN_H,
        marginBottom: DEFAULT_MARGIN_V,
        marginLeft: DEFAULT_MARGIN_H,
        backgroundColor: "#0F172A",
        backgroundOpacity: 1,
        borderTopWidth: 0,
        borderBottomColor: "#0284C7",
        borderBottomWidth: 3,
        showGrid: false,
        gridSize: 4,
        elements: [
          {
            id: uid("circle"),
            type: "CIRCLE",
            name: "Decorative Glow",
            x: w - 68,
            y: 8,
            width: 60,
            height: 60,
            zIndex: 0,
            opacity: 0.16,
            backgroundColor: "#38BDF8",
            borderWidth: 0,
          },
          {
            id: uid("logo"),
            type: "LOGO",
            name: "Company Logo",
            x: 14,
            y: 16,
            width: 64,
            height: 52,
            zIndex: 1,
            preserveAspectRatio: true,
            objectFit: "CONTAIN",
          },
          makeTextEl(uid("txt"), "Company Name", 88, 16, 250, 20, 2, "{{company.name}}", {
            fontSize: 13.5,
            bold: true,
            textColor: "#FFFFFF",
          }),
          makeTextEl(uid("txt"), "Legal Name", 88, 36, 250, 14, 3, "{{company.legal_name}}", {
            fontSize: 8,
            textColor: "#94A3B8",
          }),
          makeTextEl(uid("txt"), "Contact", 88, 52, 250, 14, 4, "{{company.tax_identifier}} · {{company.phone}}", {
            fontSize: 7.5,
            textColor: "#CBD5E1",
          }),
          makeTextEl(uid("txt"), "Doc Title", w - 180, 20, 166, 22, 5, "{{document.title}}", {
            fontSize: 13,
            bold: true,
            textAlign: "RIGHT",
            textColor: "#38BDF8",
          }),
          makeTextEl(uid("txt"), "Date", w - 180, 44, 166, 14, 6, "{{document.date}}", {
            fontSize: 8,
            textAlign: "RIGHT",
            textColor: "#CBD5E1",
          }),
        ],
      };
    },
  },
];

export const FOOTER_LAYOUT_PRESETS: PdfLayoutPreset[] = [
  {
    id: "classic-page-num",
    name: "Classic Page Number",
    description: "Company & website on left, page number on right.",
    build: createDefaultFooterDesign,
  },
  {
    id: "centered-footer",
    name: "Centered Brand",
    description: "Centered contact & page numbering.",
    build: (ps, ori) => {
      const w = getPrintableWidth(ps, ori);
      return {
        version: 2,
        width: w,
        height: 36,
        marginTop: DEFAULT_MARGIN_V,
        marginRight: DEFAULT_MARGIN_H,
        marginBottom: DEFAULT_MARGIN_V,
        marginLeft: DEFAULT_MARGIN_H,
        backgroundColor: "#FFFFFF",
        backgroundOpacity: 1,
        borderTopColor: "#E2E8F0",
        borderTopWidth: 0.75,
        borderBottomWidth: 0,
        showGrid: false,
        gridSize: 4,
        elements: [
          makeTextEl(uid("ftr"), "Company Line", 12, 5, w - 24, 14, 1, "{{company.name}} · {{company.email}} · {{company.phone}}", {
            fontSize: 7.5,
            textAlign: "CENTER",
            textColor: "#64748B",
          }),
          makeTextEl(uid("ftr"), "Page Line", 12, 19, w - 24, 12, 2, "Página {{page.number}} de {{page.total}}", {
            fontSize: 7.5,
            bold: true,
            textAlign: "CENTER",
            textColor: "#475569",
          }),
        ],
      };
    },
  },
];
