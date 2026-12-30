import type {
  UpcomingPaymentItemResponse,
  UpcomingPaymentStatus,
  UpcomingPaymentsPageResponse,
} from "../types/api";

export type UpcomingPaymentSortDir = "asc" | "desc";

export interface UpcomingPaymentsFilterState {
  customerId: string;
  status: UpcomingPaymentStatus | "";
  search: string;
  sortDir: UpcomingPaymentSortDir;
  page: number;
  size: number;
}

export interface UpcomingPaymentsQueryParams {
  customerId?: string;
  status?: UpcomingPaymentStatus;
  search?: string;
  sortDir: UpcomingPaymentSortDir;
  page: number;
  size: number;
}

export type UpcomingPaymentBadgeTone =
  | "neutral"
  | "info"
  | "success"
  | "warning"
  | "danger";

export type UpcomingPaymentViewState = "loading" | "error" | "empty" | "ready";

export interface UpcomingPayableTarget {
  saleId: string;
  installmentId: string;
  installmentNumber: number;
  installmentLabel: string;
  outstandingBalance: number;
  customerName: string;
}

export function createDefaultUpcomingPaymentsFilter(
  overrides: Partial<UpcomingPaymentsFilterState> = {}
): UpcomingPaymentsFilterState {
  return {
    customerId: overrides.customerId ?? "",
    status: overrides.status ?? "",
    search: overrides.search ?? "",
    sortDir: overrides.sortDir ?? "asc",
    page: overrides.page ?? 0,
    size: overrides.size ?? 10,
  };
}

export function buildUpcomingPaymentsQueryParams(
  filters: UpcomingPaymentsFilterState
): UpcomingPaymentsQueryParams {
  const params: UpcomingPaymentsQueryParams = {
    sortDir: filters.sortDir === "desc" ? "desc" : "asc",
    page: Math.max(0, filters.page),
    size: Math.min(100, Math.max(1, filters.size)),
  };
  if (filters.customerId.trim()) {
    params.customerId = filters.customerId.trim();
  }
  if (filters.status) {
    params.status = filters.status;
  }
  const trimmedSearch = filters.search.trim();
  if (trimmedSearch) {
    params.search = trimmedSearch;
  }
  return params;
}

export function hasActiveUpcomingPaymentFilters(
  filters: UpcomingPaymentsFilterState,
  fixedCustomerId?: string
): boolean {
  const hasCustomerFilter = !fixedCustomerId && Boolean(filters.customerId.trim());
  return hasCustomerFilter || Boolean(filters.status) || Boolean(filters.search.trim());
}

export function getUpcomingPaymentStatusTone(
  status: UpcomingPaymentStatus
): UpcomingPaymentBadgeTone {
  switch (status) {
    case "OVERDUE":
      return "danger";
    case "DUE_TODAY":
      return "warning";
    case "PARTIALLY_PAID":
      return "info";
    case "PAID":
      return "success";
    case "UPCOMING":
    default:
      return "neutral";
  }
}

export function formatUpcomingSaleReference(
  item: Pick<
    UpcomingPaymentItemResponse,
    "saleId" | "saleNumber" | "saleName" | "saleStatus" | "saleOrigin"
  >,
  locale: "pt-BR" | "en" = "pt-BR"
): { primaryRef: string; secondaryName: string | null } {
  const isSalle = item.saleStatus === "SALLE" || item.saleOrigin === "SALLE";
  const word = isSalle
    ? locale === "pt-BR"
      ? "Venda"
      : "Sale"
    : locale === "pt-BR"
      ? "Reserva"
      : "Reservation";
  const numberPart =
    item.saleNumber != null && item.saleNumber > 0
      ? `#${String(item.saleNumber).padStart(3, "0")}`
      : `#${item.saleId.slice(0, 8).toUpperCase()}`;
  const trimmedName = item.saleName?.trim() || null;
  return {
    primaryRef: `${word} ${numberPart}`,
    secondaryName: trimmedName,
  };
}

export function formatInstallmentProgress(
  installmentNumber: number,
  totalInstallments: number | null | undefined
): string {
  if (totalInstallments != null && totalInstallments > 0) {
    return `${installmentNumber}/${totalInstallments}`;
  }
  return `#${installmentNumber}`;
}

export function isOverdueRowHighlighted(
  item: Pick<UpcomingPaymentItemResponse, "overdue" | "paymentStatus">
): boolean {
  return item.overdue || item.paymentStatus === "OVERDUE";
}

export function getUpcomingPaymentViewState(params: {
  loading: boolean;
  error: string | null | undefined;
  itemCount: number;
}): UpcomingPaymentViewState {
  if (params.loading && params.itemCount === 0) return "loading";
  if (params.error) return "error";
  if (params.itemCount === 0) return "empty";
  return "ready";
}

function matchesUpcomingSearch(
  item: UpcomingPaymentItemResponse,
  normalizedSearch: string
): boolean {
  if (item.customerName.toLowerCase().includes(normalizedSearch)) {
    return true;
  }
  if (item.saleName && item.saleName.toLowerCase().includes(normalizedSearch)) {
    return true;
  }
  if (item.saleNumber != null) {
    const plain = String(item.saleNumber);
    const padded = plain.padStart(3, "0");
    if (
      plain.includes(normalizedSearch) ||
      `#${plain}`.includes(normalizedSearch) ||
      `#${padded}`.includes(normalizedSearch) ||
      `venda #${padded}`.includes(normalizedSearch) ||
      `reserva #${padded}`.includes(normalizedSearch)
    ) {
      return true;
    }
  }
  return item.saleId.toLowerCase().includes(normalizedSearch);
}

function matchesUpcomingStatus(
  item: UpcomingPaymentItemResponse,
  status: UpcomingPaymentStatus | ""
): boolean {
  if (!status) return true;
  switch (status) {
    case "UPCOMING":
      return item.paymentStatus === "UPCOMING";
    case "DUE_TODAY":
      return item.dueToday || item.paymentStatus === "DUE_TODAY";
    case "OVERDUE":
      return item.overdue || item.paymentStatus === "OVERDUE";
    case "PARTIALLY_PAID":
      return item.partiallyPaid || item.paymentStatus === "PARTIALLY_PAID";
    case "PAID":
      return item.paymentStatus === "PAID";
  }
}

export function filterAndSortUpcomingPayments(
  items: UpcomingPaymentItemResponse[],
  filters: Pick<UpcomingPaymentsFilterState, "customerId" | "status" | "search" | "sortDir">
): UpcomingPaymentItemResponse[] {
  const normalizedSearch = filters.search.trim().toLowerCase();
  const dir = filters.sortDir === "desc" ? -1 : 1;

  return items
    .filter((item) => item.outstandingBalance > 0)
    .filter((item) => !filters.customerId || item.customerId === filters.customerId)
    .filter((item) => matchesUpcomingStatus(item, filters.status))
    .filter((item) => !normalizedSearch || matchesUpcomingSearch(item, normalizedSearch))
    .sort((a, b) => {
      if (a.dueDate !== b.dueDate) {
        if (!a.dueDate) return 1;
        if (!b.dueDate) return -1;
        return a.dueDate.localeCompare(b.dueDate) * dir;
      }
      const numA = a.saleNumber ?? Number.MAX_SAFE_INTEGER;
      const numB = b.saleNumber ?? Number.MAX_SAFE_INTEGER;
      if (numA !== numB) return numA - numB;
      if (a.installmentNumber !== b.installmentNumber) {
        return a.installmentNumber - b.installmentNumber;
      }
      return a.installmentId.localeCompare(b.installmentId);
    });
}

export function buildPayableTargetFromUpcomingItem(
  item: UpcomingPaymentItemResponse,
  locale: "pt-BR" | "en" = "pt-BR"
): UpcomingPayableTarget {
  const { primaryRef } = formatUpcomingSaleReference(item, locale);
  const instWord = locale === "pt-BR" ? "Parcela" : "Installment";
  const progress = formatInstallmentProgress(item.installmentNumber, item.totalInstallments);
  return {
    saleId: item.saleId,
    installmentId: item.installmentId,
    installmentNumber: item.installmentNumber,
    installmentLabel: `${primaryRef} — ${instWord} ${progress}`,
    outstandingBalance: item.outstandingBalance,
    customerName: item.customerName,
  };
}

export interface UpcomingPaymentsControllerState {
  filters: UpcomingPaymentsFilterState;
  data: UpcomingPaymentsPageResponse | null;
  loading: boolean;
  error: string | null;
}

export interface UpcomingPaymentsController {
  getState: () => UpcomingPaymentsControllerState;
  load: () => Promise<UpcomingPaymentsControllerState>;
  refresh: () => Promise<UpcomingPaymentsControllerState>;
  setCustomerId: (customerId: string) => Promise<UpcomingPaymentsControllerState>;
  setStatus: (status: UpcomingPaymentStatus | "") => Promise<UpcomingPaymentsControllerState>;
  setSearch: (search: string) => Promise<UpcomingPaymentsControllerState>;
  toggleSortDir: () => Promise<UpcomingPaymentsControllerState>;
  setPage: (page: number) => Promise<UpcomingPaymentsControllerState>;
  setSize: (size: number) => Promise<UpcomingPaymentsControllerState>;
  resetFilters: (fixedCustomerId?: string) => Promise<UpcomingPaymentsControllerState>;
}

export function createUpcomingPaymentsController(
  fetcher: (params: UpcomingPaymentsQueryParams) => Promise<UpcomingPaymentsPageResponse>,
  initialFilters?: Partial<UpcomingPaymentsFilterState>
): UpcomingPaymentsController {
  let state: UpcomingPaymentsControllerState = {
    filters: createDefaultUpcomingPaymentsFilter(initialFilters),
    data: null,
    loading: false,
    error: null,
  };

  const getState = (): UpcomingPaymentsControllerState => ({
    ...state,
    filters: { ...state.filters },
  });

  const load = async (): Promise<UpcomingPaymentsControllerState> => {
    state = { ...state, loading: true, error: null };
    try {
      const response = await fetcher(buildUpcomingPaymentsQueryParams(state.filters));
      state = { ...state, data: response, loading: false, error: null };
    } catch (err) {
      const message =
        err instanceof Error && err.message.trim()
          ? err.message.trim()
          : "Failed to load upcoming payments";
      state = { ...state, loading: false, error: message };
    }
    return getState();
  };

  const updateAndLoad = (
    patch: Partial<UpcomingPaymentsFilterState>
  ): Promise<UpcomingPaymentsControllerState> => {
    state = {
      ...state,
      filters: { ...state.filters, ...patch },
    };
    return load();
  };

  return {
    getState,
    load,
    refresh: load,
    setCustomerId: (customerId) => updateAndLoad({ customerId, page: 0 }),
    setStatus: (status) => updateAndLoad({ status, page: 0 }),
    setSearch: (search) => updateAndLoad({ search, page: 0 }),
    toggleSortDir: () =>
      updateAndLoad({
        sortDir: state.filters.sortDir === "asc" ? "desc" : "asc",
        page: 0,
      }),
    setPage: (page) => updateAndLoad({ page: Math.max(0, page) }),
    setSize: (size) => updateAndLoad({ size: Math.min(100, Math.max(1, size)), page: 0 }),
    resetFilters: (fixedCustomerId) =>
      updateAndLoad({
        customerId: fixedCustomerId ?? "",
        status: "",
        search: "",
        sortDir: "asc",
        page: 0,
      }),
  };
}
