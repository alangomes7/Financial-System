import { apiFetchBlob, apiRequest, apiUpload } from "./api-client";
import type {
  AuthTokenResponse,
  AutomaticReminderGenerationResponse,
  BackupInfoResponse,
  CompanyResponse,
  CompanySettingsResponse,
  CompanyStatus,
  ConnectWhatsAppRequest,
  CreateCompanyRequest,
  CreateCustomerRequest,
  CreatePaymentRequest,
  CreateProductRequest,
  CreateReminderRequest,
  CreateReservationPaymentRequest,
  CreateReservationRequest,
  CreateSaleRequest,
  CreateStockMovementRequest,
  CurrentUserResponse,
  CustomerFinancialHistoryResponse,
  CustomerResponse,
  DesktopFirstRunSetupRequest,
  DesktopSetupStatusResponse,
  FinancialSummaryResponse,
  InstallmentResponse,
  InstallmentStatus,
  InventoryReportResponse,
  LoginRequest,
  MarkReminderSentRequest,
  MonthlyFinancialReportResponse,
  NotificationChannel,
  NotificationStatus,
  OverdueInstallmentResponse,
  PaymentActionRequest,
  PaymentMethod,
  PaymentResponse,
  PaymentStatus,
  ProductResponse,
  RefreshTokenRequest,
  ReminderDeliveryResponse,
  ReminderResponse,
  ReminderTriggerType,
  ReservationPaymentActionRequest,
  ReservationPaymentResponse,
  ReservationResponse,
  ReservationStatus,
  ReservationSummaryResponse,
  RotateWhatsAppTokenRequest,
  SaleResponse,
  SaleStatus,
  StageRestoreResponse,
  StockMovementResponse,
  StockMovementType,
  StockValidationRequest,
  StockValidationResult,
  UpdateCompanyRequest,
  UpdateCompanySettingsRequest,
  UpdateCustomerRequest,
  UpdateInstallmentDueDateRequest,
  UpdateInstallmentScheduleRequest,
  UpdateProductRequest,
  UpdateReminderRequest,
  UpdateReservationRequest,
  WhatsAppIntegrationResponse,
  WhatsAppSetupInstructionsResponse,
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
  me: () => apiRequest<CurrentUserResponse>("/api/auth/me"),
};

export const companyApi = {
  me: () => apiRequest<CompanyResponse>("/api/company/me"),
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
  list: (search?: string) =>
    apiRequest<CustomerResponse[]>("/api/customers", {
      query: { search },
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
  delete: (id: string) =>
    apiRequest<void>(`/api/customers/${id}`, {
      method: "DELETE",
    }),
};

export const productsApi = {
  list: (search?: string) =>
    apiRequest<ProductResponse[]>("/api/products", {
      query: { search },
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
  cancel: (id: string) =>
    apiRequest<SaleResponse>(`/api/sales/${id}/cancel`, {
      method: "POST",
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
};

export const remindersApi = {
  list: (params?: {
    status?: NotificationStatus;
    customerId?: string;
    installmentId?: string;
    triggerType?: ReminderTriggerType;
    channel?: NotificationChannel;
    externalOnly?: boolean;
  }) =>
    apiRequest<ReminderResponse[]>("/api/reminders", {
      query: params,
    }),
  get: (id: string) => apiRequest<ReminderResponse>(`/api/reminders/${id}`),
  create: (data: CreateReminderRequest) =>
    apiRequest<ReminderResponse>("/api/reminders", {
      method: "POST",
      body: data,
    }),
  createWithFiles: (
    data: CreateReminderRequest,
    files: File[],
    onProgress?: (percent: number) => void
  ) => {
    const formData = new FormData();
    formData.append("request", new Blob([JSON.stringify(data)], { type: "application/json" }));
    for (const file of files) {
      formData.append("files", file);
    }
    return apiUpload<ReminderResponse>("/api/reminders", formData, { onProgress });
  },
  uploadAttachments: (
    id: string,
    files: File[],
    onProgress?: (percent: number) => void
  ) => {
    const formData = new FormData();
    for (const file of files) {
      formData.append("files", file);
    }
    return apiUpload<ReminderResponse>(`/api/reminders/${id}/attachments`, formData, {
      onProgress,
    });
  },
  deleteAttachment: (reminderId: string, attachmentId: string) =>
    apiRequest<ReminderResponse>(`/api/reminders/${reminderId}/attachments/${attachmentId}`, {
      method: "DELETE",
    }),
  fetchAttachmentBlob: (reminderId: string, attachmentId: string, download = false) =>
    apiFetchBlob(`/api/reminders/${reminderId}/attachments/${attachmentId}/content`, {
      query: { download },
    }),
  update: (id: string, data: UpdateReminderRequest) =>
    apiRequest<ReminderResponse>(`/api/reminders/${id}`, {
      method: "PUT",
      body: data,
    }),
  cancel: (id: string) =>
    apiRequest<ReminderResponse>(`/api/reminders/${id}/cancel`, {
      method: "POST",
    }),
  sendNow: (id: string) =>
    apiRequest<ReminderResponse>(`/api/reminders/${id}/send`, {
      method: "POST",
    }),
  markSent: (id: string, data?: MarkReminderSentRequest) =>
    apiRequest<ReminderResponse>(`/api/reminders/${id}/mark-sent`, {
      method: "POST",
      body: data ?? {},
    }),
  deliveries: (id: string) =>
    apiRequest<ReminderDeliveryResponse[]>(`/api/reminders/${id}/deliveries`),
  generateAutomatic: () =>
    apiRequest<AutomaticReminderGenerationResponse>("/api/reminders/generate-automatic", {
      method: "POST",
    }),
};

export const settingsApi = {
  get: () => apiRequest<CompanySettingsResponse>("/api/settings"),
  update: (data: UpdateCompanySettingsRequest) =>
    apiRequest<CompanySettingsResponse>("/api/settings", {
      method: "PUT",
      body: data,
    }),
};

export const whatsappApi = {
  getIntegration: () => apiRequest<WhatsAppIntegrationResponse>("/api/whatsapp/integration"),
  connectOrUpdate: (data: ConnectWhatsAppRequest) =>
    apiRequest<WhatsAppIntegrationResponse>("/api/whatsapp/integration", {
      method: "PUT",
      body: data,
    }),
  completeEmbeddedSignup: (data: ConnectWhatsAppRequest) =>
    apiRequest<WhatsAppIntegrationResponse>("/api/whatsapp/integration/embedded-signup", {
      method: "POST",
      body: data,
    }),
  rotateToken: (data: RotateWhatsAppTokenRequest) =>
    apiRequest<WhatsAppIntegrationResponse>("/api/whatsapp/integration/rotate-token", {
      method: "POST",
      body: data,
    }),
  disconnect: () =>
    apiRequest<WhatsAppIntegrationResponse>("/api/whatsapp/integration/disconnect", {
      method: "POST",
    }),
  setupInstructions: () =>
    apiRequest<WhatsAppSetupInstructionsResponse>("/api/whatsapp/setup-instructions"),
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
  create: (destinationPath?: string | null) =>
    apiRequest<BackupInfoResponse>("/api/desktop/backups", {
      method: "POST",
      body: destinationPath ? { destinationPath } : {},
    }),
  inspect: (filePath: string) =>
    apiRequest<BackupInfoResponse>("/api/desktop/backups/inspect", {
      method: "POST",
      body: { filePath },
    }),
  stageRestore: (filePath: string) =>
    apiRequest<StageRestoreResponse>("/api/desktop/backups/stage-restore", {
      method: "POST",
      body: { filePath },
    }),
};

export const reservationsApi = {
  list: (params?: { customerId?: string; status?: ReservationStatus }) =>
    apiRequest<ReservationResponse[]>("/api/reservations", {
      query: {
        customerId: params?.customerId,
        status: params?.status,
      },
    }),
  summary: () =>
    apiRequest<ReservationSummaryResponse>("/api/reservations/summary"),
  getById: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}`),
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
  deliver: (id: string) =>
    apiRequest<ReservationResponse>(`/api/reservations/${id}/deliver`, {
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
  downloadPdf: (id: string) =>
    apiFetchBlob(`/api/reservations/${id}/pdf`),
};
