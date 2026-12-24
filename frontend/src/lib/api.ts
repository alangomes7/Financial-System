import { apiFetchBlob, apiRequest, apiUpload } from "./api-client";
import type {
  ApplyCustomerCreditRequest,
  AuthTokenResponse,
  BackupInfoResponse,
  BackupScheduleConfig,
  CompanyResponse,
  CompanySettingsResponse,
  CompanyStatus,
  CreateCompanyRequest,
  CreateCustomerRequest,
  CreatePaymentRequest,
  CreateProductRequest,
  CreateReservationPaymentRequest,
  CreateReservationRequest,
  CreateSaleRequest,
  CreateStockMovementRequest,
  CurrentUserResponse,
  CustomerCreditResponse,
  CustomerDebitResponse,
  CustomerFinancialHistoryResponse,
  CustomerReconciliationSummaryResponse,
  CustomerResponse,
  DesktopFirstRunSetupRequest,
  DesktopSetupStatusResponse,
  FinancialSummaryResponse,
  InstallmentResponse,
  InstallmentStatus,
  InventoryReportResponse,
  LoginRequest,
  MonthlyFinancialReportResponse,
  OverdueInstallmentResponse,
  PaymentActionRequest,
  PaymentMethod,
  PaymentResponse,
  PaymentStatus,
  ProductResponse,
  RefreshTokenRequest,
  ReservationPaymentActionRequest,
  ReservationPaymentResponse,
  ReservationResponse,
  ReservationStatus,
  ReservationSummaryResponse,
  ResetCompanyCredentialsRequest,
  SaleResponse,
  SaleStatus,
  SettleCustomerDebitRequest,
  StageRestoreResponse,
  StockMovementResponse,
  StockMovementType,
  StockValidationRequest,
  StockValidationResult,
  UpdateCompanyBrandingRequest,
  UpdateCompanyRequest,
  UpdateCompanySettingsRequest,
  UpdateCustomerRequest,
  UpdateInstallmentDueDateRequest,
  UpdateInstallmentScheduleRequest,
  UpdateOwnCredentialsRequest,
  UpdatePaymentRequest,
  UpdateProductRequest,
  CompanyPdfSettingsResponse,
  PdfAssetResponse,
  UpdateCompanyPdfSettingsRequest,
  UpdateReservationPaymentRequest,
  UpdateReservationRequest,
  UpdateReservationStatusRequest,
  UpdateReservationInstallmentScheduleRequest,
  AddReservationInstallmentRequest,
} from "@/types/api";

export const authApi = {
  login: (data: LoginRequest) =>
    apiRequest<AuthTokenResponse>("/api/auth/login", {
      method: "POST",
      body: data,
      skipAuth: true,
    }),
  refreshCompany: (data: RefreshTokenRequest) =>
    apiRequest<AuthTokenResponse>("/api/auth/refresh", {
      method: "POST",
      body: data,
      skipAuth: true,
    }),
  refreshAdmin: (data: RefreshTokenRequest) =>
    apiRequest<AuthTokenResponse>("/api/admin/auth/refresh", {
      method: "POST",
      body: data,
      skipAuth: true,
    }),
  logoutCompany: (refreshToken: string | null, accessToken?: string | null) =>
    apiRequest<void>("/api/auth/logout", {
      method: "POST",
      body: { refreshToken },
      headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : undefined,
      skipAuth: true,
      skipRefresh: true,
    }),
  logoutAdmin: (refreshToken: string | null, accessToken?: string | null) =>
    apiRequest<void>("/api/admin/auth/logout", {
      method: "POST",
      body: { refreshToken },
      headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : undefined,
      skipAuth: true,
      skipRefresh: true,
    }),
  me: () => apiRequest<CurrentUserResponse>("/api/auth/me"),
  updateOwnCredentials: (data: UpdateOwnCredentialsRequest) =>
    apiRequest<CurrentUserResponse>("/api/auth/me/credentials", {
      method: "PUT",
      body: data,
    }),
  updateAdminCredentials: (data: UpdateOwnCredentialsRequest) =>
    apiRequest<CurrentUserResponse>("/api/admin/auth/credentials", {
      method: "PUT",
      body: data,
    }),
};

export const companyApi = {
  me: () => apiRequest<CompanyResponse>("/api/company/me"),
  updateMe: (data: UpdateCompanyRequest) =>
    apiRequest<CompanyResponse>("/api/company/me", {
      method: "PUT",
      body: data,
    }),
  updateMyCredentials: (data: UpdateOwnCredentialsRequest) =>
    apiRequest<CurrentUserResponse>("/api/company/me/credentials", {
      method: "PUT",
      body: data,
    }),
  updateBranding: (data: UpdateCompanyBrandingRequest) =>
    apiRequest<CompanySettingsResponse>("/api/company/me/branding", {
      method: "PUT",
      body: data,
    }),
  uploadLogo: (file: File, onProgress?: (percent: number) => void) => {
    const formData = new FormData();
    formData.append("file", file);
    return apiUpload<CompanySettingsResponse>("/api/company/me/logo", formData, {
      onProgress,
    });
  },
  deleteLogo: () =>
    apiRequest<CompanySettingsResponse>("/api/company/me/logo", {
      method: "DELETE",
    }),
  fetchLogoBlob: () => apiFetchBlob("/api/company/me/logo"),
};

export const adminCompaniesApi = {
  list: (status?: CompanyStatus) =>
    apiRequest<CompanyResponse[]>("/api/admin/companies", {
      query: { status },
    }),
  get: (id: string) => apiRequest<CompanyResponse>(`/api/admin/companies/${id}`),
  create: (data: CreateCompanyRequest) =>
    apiRequest<CompanyResponse>("/api/admin/companies", {
      method: "POST",
      body: data,
    }),
  update: (id: string, data: UpdateCompanyRequest) =>
    apiRequest<CompanyResponse>(`/api/admin/companies/${id}`, {
      method: "PUT",
      body: data,
    }),
  resetCredentials: (id: string, data: ResetCompanyCredentialsRequest) =>
    apiRequest<CompanyResponse>(`/api/admin/companies/${id}/credentials`, {
      method: "PUT",
      body: data,
    }),
  activate: (id: string) =>
    apiRequest<CompanyResponse>(`/api/admin/companies/${id}/activate`, {
      method: "POST",
    }),
  deactivate: (id: string) =>
    apiRequest<CompanyResponse>(`/api/admin/companies/${id}/deactivate`, {
      method: "POST",
    }),
};

export const dashboardApi = {
  financialSummary: () =>
    apiRequest<FinancialSummaryResponse>("/api/dashboard/financial-summary"),
  overdueInstallments: () =>
    apiRequest<OverdueInstallmentResponse[]>("/api/dashboard/overdue-installments"),
  monthlyReport: (year?: number) =>
    apiRequest<MonthlyFinancialReportResponse>("/api/dashboard/monthly-report", {
      query: { year },
    }),
  inventoryReport: (lowStockThreshold = 5) =>
    apiRequest<InventoryReportResponse>("/api/dashboard/inventory-report", {
      query: { lowStockThreshold },
    }),
};

export const customersApi = {
  list: (search?: string, includeInactive?: boolean) =>
    apiRequest<CustomerResponse[]>("/api/customers", {
      query: { search, includeInactive: includeInactive ? true : undefined },
    }),
  get: (id: string) => apiRequest<CustomerResponse>(`/api/customers/${id}`),
  financialHistory: (id: string) =>
    apiRequest<CustomerFinancialHistoryResponse>(`/api/customers/${id}/financial-history`),
  create: (data: CreateCustomerRequest) =>
    apiRequest<CustomerResponse>("/api/customers", {
      method: "POST",
      body: data,
    }),
  update: (id: string, data: UpdateCustomerRequest) =>
    apiRequest<CustomerResponse>(`/api/customers/${id}`, {
      method: "PUT",
      body: data,
    }),
  uploadPhoto: (id: string, file: File, onProgress?: (percent: number) => void) => {
    const formData = new FormData();
    formData.append("file", file);
    return apiUpload<CustomerResponse>(`/api/customers/${id}/photo`, formData, {
      onProgress,
    });
  },
  deletePhoto: (id: string) =>
    apiRequest<CustomerResponse>(`/api/customers/${id}/photo`, {
      method: "DELETE",
    }),
  fetchPhotoBlob: (id: string) => apiFetchBlob(`/api/customers/${id}/photo`),
  deactivate: (id: string) =>
    apiRequest<CustomerResponse>(`/api/customers/${id}/deactivate`, {
      method: "POST",
    }),
  delete: (id: string) =>
    apiRequest<void>(`/api/customers/${id}`, {
      method: "DELETE",
    }),
};

export const productsApi = {
  list: (search?: string, includeInactive?: boolean) =>
    apiRequest<ProductResponse[]>("/api/products", {
      query: { search, includeInactive: includeInactive ? true : undefined },
    }),
  get: (id: string) => apiRequest<ProductResponse>(`/api/products/${id}`),
  create: (data: CreateProductRequest) =>
    apiRequest<ProductResponse>("/api/products", {
      method: "POST",
      body: data,
    }),
  update: (id: string, data: UpdateProductRequest) =>
    apiRequest<ProductResponse>(`/api/products/${id}`, {
      method: "PUT",
      body: data,
    }),
  deactivate: (id: string) =>
    apiRequest<ProductResponse>(`/api/products/${id}/deactivate`, {
      method: "POST",
    }),
  delete: (id: string) =>
    apiRequest<void>(`/api/products/${id}`, {
      method: "DELETE",
    }),
};

export const inventoryApi = {
  listMovements: (params?: { productId?: string; movementType?: StockMovementType }) =>
    apiRequest<StockMovementResponse[]>("/api/inventory/movements", {
      query: params,
    }),
  recordMovement: (data: CreateStockMovementRequest) =>
    apiRequest<StockMovementResponse>("/api/inventory/movements", {
      method: "POST",
      body: data,
    }),
  validateStock: (data: StockValidationRequest) =>
    apiRequest<StockValidationResult[]>("/api/inventory/validate", {
      method: "POST",
      body: data,
    }),
};

export const salesApi = {
  list: (params?: { customerId?: string; status?: SaleStatus }) =>
    apiRequest<SaleResponse[]>("/api/sales", {
      query: params,
    }),
  get: (id: string) => apiRequest<SaleResponse>(`/api/sales/${id}`),
  create: (data: CreateSaleRequest) =>
    apiRequest<SaleResponse>("/api/sales", {
      method: "POST",
      body: data,
    }),
  confirm: (id: string) =>
    apiRequest<SaleResponse>(`/api/sales/${id}/confirm`, {
      method: "POST",
    }),
  cancel: (
    id: string,
    data?: { password: string; reason?: string | null; excludePendingPayments?: boolean }
  ) =>
    apiRequest<SaleResponse>(`/api/sales/${id}/cancel`, {
      method: "POST",
      body: data,
    }),
  recalculateSchedule: (id: string, data: UpdateInstallmentScheduleRequest) =>
    apiRequest<SaleResponse>(`/api/sales/${id}/installment-schedule`, {
      method: "PUT",
      body: data,
    }),
  downloadSummaryPdf: (params?: { customerId?: string; status?: SaleStatus }) =>
    apiFetchBlob("/api/sales/summary-pdf", { query: params }),
  downloadSalePdf: (id: string) => apiFetchBlob(`/api/sales/${id}/summary-pdf`),
};

export const installmentsApi = {
  list: (params?: {
    saleId?: string;
    status?: InstallmentStatus;
    overdueOnly?: boolean;
  }) =>
    apiRequest<InstallmentResponse[]>("/api/installments", {
      query: params,
    }),
  get: (id: string) => apiRequest<InstallmentResponse>(`/api/installments/${id}`),
  updateDueDate: (id: string, data: UpdateInstallmentDueDateRequest) =>
    apiRequest<InstallmentResponse>(`/api/installments/${id}/due-date`, {
      method: "PUT",
      body: data,
    }),
};

export const paymentsApi = {
  register: (installmentId: string, data: CreatePaymentRequest) =>
    apiRequest<PaymentResponse>(`/api/installments/${installmentId}/payments`, {
      method: "POST",
      body: data,
    }),
  list: (params?: {
    installmentId?: string;
    saleId?: string;
    status?: PaymentStatus;
    paymentMethod?: PaymentMethod;
  }) =>
    apiRequest<PaymentResponse[]>("/api/payments", {
      query: params,
    }),
  get: (id: string) => apiRequest<PaymentResponse>(`/api/payments/${id}`),
  update: (id: string, data: UpdatePaymentRequest) =>
    apiRequest<PaymentResponse>(`/api/payments/${id}`, {
      method: "PUT",
      body: data,
    }),
  cancel: (id: string, data?: PaymentActionRequest) =>
    apiRequest<PaymentResponse>(`/api/payments/${id}/cancel`, {
      method: "POST",
      body: data || {},
    }),
  refund: (id: string, data?: PaymentActionRequest) =>
    apiRequest<PaymentResponse>(`/api/payments/${id}/refund`, {
      method: "POST",
      body: data || {},
    }),
  delete: (id: string) =>
    apiRequest<void>(`/api/payments/${id}`, {
      method: "DELETE",
    }),
};

export const settingsApi = {
  get: () => apiRequest<CompanySettingsResponse>("/api/settings"),
  update: (data: UpdateCompanySettingsRequest) =>
    apiRequest<CompanySettingsResponse>("/api/settings", {
      method: "PUT",
      body: data,
    }),
  updateBranding: (data: {
    brandPrimaryColor?: string | null;
    brandSecondaryColor?: string | null;
    brandAccentColor?: string | null;
  }) =>
    apiRequest<CompanySettingsResponse>("/api/settings/branding", {
      method: "PUT",
      body: data,
    }),
  uploadLogo: (file: File, onProgress?: (percent: number) => void) => {
    const formData = new FormData();
    formData.append("file", file);
    return apiUpload<CompanySettingsResponse>("/api/settings/branding/logo", formData, {
      onProgress,
    });
  },
  deleteLogo: () =>
    apiRequest<CompanySettingsResponse>("/api/settings/branding/logo", {
      method: "DELETE",
    }),
  fetchLogoBlob: () => apiFetchBlob("/api/settings/branding/logo"),
};

export const desktopSetupApi = {
  status: () =>
    apiRequest<DesktopSetupStatusResponse>("/api/desktop/setup/status", {
      skipAuth: true,
    }),
  initialize: (data: DesktopFirstRunSetupRequest) =>
    apiRequest<AuthTokenResponse>("/api/desktop/setup/initialize", {
      method: "POST",
      body: data,
      skipAuth: true,
    }),
};

export const desktopBackupApi = {
  list: () => apiRequest<BackupInfoResponse[]>("/api/desktop/backups"),
  create: (destinationPath?: string | null, encryptionPassword?: string | null) =>
    apiRequest<BackupInfoResponse>("/api/desktop/backups", {
      method: "POST",
      body: {
        ...(destinationPath ? { destinationPath } : {}),
        ...(encryptionPassword ? { encryptionPassword } : {}),
      },
    }),
  download: (fileName: string) =>
    apiFetchBlob("/api/desktop/backups/download", {
      query: { fileName },
    }),
  inspect: (filePath: string, encryptionPassword?: string | null) =>
    apiRequest<BackupInfoResponse>("/api/desktop/backups/inspect", {
      method: "POST",
      body: {
        filePath,
        ...(encryptionPassword ? { encryptionPassword } : {}),
      },
    }),
  stageRestore: (
    filePath: string,
    password: string,
    encryptionPassword?: string | null
  ) =>
    apiRequest<StageRestoreResponse>("/api/desktop/backups/stage-restore", {
      method: "POST",
      body: {
        filePath,
        password,
        ...(encryptionPassword ? { encryptionPassword } : {}),
      },
    }),
  getSchedule: () => apiRequest<BackupScheduleConfig>("/api/desktop/backups/schedule"),
  updateSchedule: (config: BackupScheduleConfig) =>
    apiRequest<BackupScheduleConfig>("/api/desktop/backups/schedule", {
      method: "PUT",
      body: config,
    }),
};

export const reservationsApi = {
  list: (params?: {
    customerId?: string;
    status?: ReservationStatus;
    view?: "reservations" | "salles";
  }) =>
    apiRequest<ReservationResponse[]>("/api/reservations", {
      query: {
        customerId: params?.customerId,
        status: params?.status,
        view: params?.view,
      },
    }),
  summary: () =>
    apiRequest<ReservationSummaryResponse>("/api/reservations/summary"),
  listPayments: (params?: {
    reservationId?: string;
    status?: PaymentStatus;
    paymentMethod?: PaymentMethod;
  }) =>
    apiRequest<ReservationPaymentResponse[]>("/api/reservations/payments", {
      query: {
        reservationId: params?.reservationId,
        status: params?.status,
        paymentMethod: params?.paymentMethod,
      },
    }),
  getById: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}`),
  delete: (id: string) =>
    apiRequest<void>(`/api/reservations/${id}`, {
      method: "DELETE",
    }),
  updateName: (id: string, data: { saleName?: string; customName: boolean }) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/name`, {
      method: "PATCH",
      body: data,
    }),
  create: (data: CreateReservationRequest) =>
    apiRequest<ReservationResponse>("/api/reservations", {
      method: "POST",
      body: data,
    }),
  update: (id: string, data: UpdateReservationRequest) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}`, {
      method: "PUT",
      body: data,
    }),
  updateStatus: (id: string, data: UpdateReservationStatusRequest) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/status`, {
      method: "PATCH",
      body: data,
    }),
  complete: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/complete`, {
      method: "POST",
    }),
  addInstallment: (id: string, data: AddReservationInstallmentRequest) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/installments`, {
      method: "POST",
      body: data,
    }),
  updateInstallmentSchedule: (
    id: string,
    data: UpdateReservationInstallmentScheduleRequest
  ) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/installments/schedule`, {
      method: "PUT",
      body: data,
    }),
  deliver: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/complete`, {
      method: "POST",
    }),
  cancel: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/cancel`, {
      method: "POST",
    }),
  recordPayment: (id: string, data: CreateReservationPaymentRequest) =>
    apiRequest<ReservationPaymentResponse>(`/api/reservations/${id}/payments`, {
      method: "POST",
      body: data,
    }),
  updatePayment: (
    reservationId: string,
    paymentId: string,
    data: UpdateReservationPaymentRequest
  ) =>
    apiRequest<ReservationPaymentResponse>(
      `/api/reservations/${reservationId}/payments/${paymentId}`,
      {
        method: "PUT",
        body: data,
      }
    ),
  cancelPayment: (
    reservationId: string,
    paymentId: string,
    data?: ReservationPaymentActionRequest
  ) =>
    apiRequest<ReservationPaymentResponse>(
      `/api/reservations/${reservationId}/payments/${paymentId}/cancel`,
      {
        method: "POST",
        body: data ?? {},
      }
    ),
  refundPayment: (
    reservationId: string,
    paymentId: string,
    data?: ReservationPaymentActionRequest
  ) =>
    apiRequest<ReservationPaymentResponse>(
      `/api/reservations/${reservationId}/payments/${paymentId}/refund`,
      {
        method: "POST",
        body: data ?? {},
      }
    ),
  deletePayment: (reservationId: string, paymentId: string) =>
    apiRequest<void>(`/api/reservations/${reservationId}/payments/${paymentId}`, {
      method: "DELETE",
    }),
  downloadPdf: (id: string) =>
    apiFetchBlob(`/api/reservations/${id}/pdf`),
};

export const reconciliationApi = {
  getCustomerSummary: (customerId: string) =>
    apiRequest<CustomerReconciliationSummaryResponse>(
      `/api/reconciliation/customers/${customerId}`
    ),
  applyCredit: (creditId: string, data: ApplyCustomerCreditRequest) =>
    apiRequest<CustomerCreditResponse>(`/api/reconciliation/credits/${creditId}/apply`, {
      method: "POST",
      body: data,
    }),
  settleDebit: (debitId: string, data: SettleCustomerDebitRequest) =>
    apiRequest<CustomerDebitResponse>(`/api/reconciliation/debits/${debitId}/settle`, {
      method: "POST",
      body: data,
    }),
};

export const pdfDesignApi = {
  get: () => apiRequest<CompanyPdfSettingsResponse>("/api/settings/pdf-design"),
  update: (data: UpdateCompanyPdfSettingsRequest) =>
    apiRequest<CompanyPdfSettingsResponse>("/api/settings/pdf-design", {
      method: "PUT",
      body: data,
    }),
  reset: () =>
    apiRequest<CompanyPdfSettingsResponse>("/api/settings/pdf-design/reset", {
      method: "POST",
    }),
  previewPdf: (data: UpdateCompanyPdfSettingsRequest) =>
    apiFetchBlob("/api/settings/pdf-design/preview", {
      method: "POST",
      body: data,
    }),
  listAssets: () => apiRequest<PdfAssetResponse[]>("/api/settings/pdf-design/assets"),
  uploadAsset: (file: File, onProgress?: (percent: number) => void) => {
    const formData = new FormData();
    formData.append("file", file);
    return apiUpload<PdfAssetResponse>("/api/settings/pdf-design/assets", formData, {
      onProgress,
    });
  },
  fetchAssetBlob: (assetId: string) =>
    apiFetchBlob(`/api/settings/pdf-design/assets/${assetId}`),
  deleteAsset: (assetId: string) =>
    apiRequest<void>(`/api/settings/pdf-design/assets/${assetId}`, {
      method: "DELETE",
    }),
};
