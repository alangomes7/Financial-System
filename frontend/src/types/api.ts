export type AccountType = "SYSTEM_ADMIN" | "COMPANY_ACCOUNT";

export type CompanyStatus = "ACTIVE" | "INACTIVE";

export type StockMovementType =
  | "SALE"
  | "PURCHASE"
  | "ADJUSTMENT"
  | "RETURN"
  | "CANCELLATION";

export type SaleStatus = "DRAFT" | "CONFIRMED" | "CANCELLED";

export type SaleFinancialStatus =
  | "UNPAID"
  | "PARTIALLY_PAID"
  | "PAID"
  | "OVERDUE"
  | "CANCELLED";

export type InstallmentStatus = "PENDING" | "PARTIALLY_PAID" | "PAID" | "OVERDUE";

export type PaymentMethod =
  | "PIX"
  | "CASH"
  | "CREDIT_CARD"
  | "DEBIT_CARD"
  | "BANK_TRANSFER"
  | "OTHER";

export type PaymentStatus = "CONFIRMED" | "CANCELLED" | "REFUNDED";

export type ReservationStatus =
  | "PENDING"
  | "PARTIALLY_PAID"
  | "FULLY_PAID"
  | "DELIVERED"
  | "CANCELLED";

export type NotificationChannel = "WHATSAPP" | "EXTERNAL" | "EMAIL" | "SMS";

export type NotificationStatus =
  | "PENDING"
  | "PROCESSING"
  | "SENT"
  | "DELIVERED"
  | "READ"
  | "FAILED"
  | "CANCELLED";

export type ReminderTriggerType = "MANUAL" | "AUTOMATIC";

export type WhatsAppIntegrationStatus =
  | "PENDING"
  | "CONNECTED"
  | "DISCONNECTED"
  | "ERROR";

export interface FieldValidationError {
  field: string;
  message: string;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors?: FieldValidationError[];
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface AuthTokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  accountType: AccountType;
  accountId: string;
  companyId: string | null;
  email: string;
}

export interface CurrentUserResponse {
  accountId: string;
  accountType: AccountType;
  companyId: string | null;
  email: string;
}

export interface AddressDto {
  postalCode?: string | null;
  street?: string | null;
  number?: string | null;
  complement?: string | null;
  neighborhood?: string | null;
  city?: string | null;
  state?: string | null;
}

export type CompanyAddressDto = AddressDto;
export type CustomerAddressDto = AddressDto;

export interface CompanyResponse {
  id: string;
  taxIdentifier: string;
  name: string;
  email: string;
  phone: string | null;
  address: CompanyAddressDto | null;
  status: CompanyStatus;
  accountEmail: string;
  accountEnabled: boolean;
  lastLoginAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCompanyRequest {
  taxIdentifier: string;
  name: string;
  email: string;
  phone?: string | null;
  address?: CompanyAddressDto | null;
  accountEmail: string;
  accountPassword: string;
}

export interface UpdateCompanyRequest {
  taxIdentifier: string;
  name: string;
  email: string;
  phone?: string | null;
  address?: CompanyAddressDto | null;
}

export interface CustomerResponse {
  id: string;
  cpf: string;
  name: string;
  photo: string | null;
  whatsapp: string | null;
  address: CustomerAddressDto | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCustomerRequest {
  cpf: string;
  name: string;
  photo?: string | null;
  whatsapp?: string | null;
  address?: CustomerAddressDto | null;
}

export interface UpdateCustomerRequest {
  cpf: string;
  name: string;
  photo?: string | null;
  whatsapp?: string | null;
  address?: CustomerAddressDto | null;
}

export interface ProductResponse {
  id: string;
  name: string;
  quantity: number;
  price: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProductRequest {
  name: string;
  quantity: number;
  price: number;
}

export interface UpdateProductRequest {
  name: string;
  price: number;
}

export interface StockMovementResponse {
  id: string;
  productId: string;
  saleId: string | null;
  movementType: StockMovementType;
  quantityChange: number;
  previousQuantity: number;
  newQuantity: number;
  reason: string | null;
  createdAt: string;
}

export interface CreateStockMovementRequest {
  productId: string;
  movementType: StockMovementType;
  quantityChange: number;
  reason?: string | null;
}

export interface StockValidationItemRequest {
  productId: string;
  requestedQuantity: number;
}

export interface StockValidationRequest {
  items: StockValidationItemRequest[];
}

export interface StockValidationResult {
  productId: string;
  productName: string;
  availableQuantity: number;
  requestedQuantity: number;
  sufficient: boolean;
}

export interface CreateSaleItemRequest {
  productId: string;
  quantity: number;
}

export interface CreateSaleRequest {
  customerId: string;
  saleDate?: string | null;
  discountAmount?: number | null;
  notes?: string | null;
  items: CreateSaleItemRequest[];
  installmentCount: number;
  firstDueDate: string;
  installmentIntervalDays?: number | null;
  confirm: boolean;
  paymentDay?: number | null;
}

export interface SaleItemResponse {
  id: string;
  productId: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  subtotal: number;
}

export interface InstallmentResponse {
  id: string;
  saleId: string;
  installmentNumber: number;
  amount: number;
  paidAmount: number;
  outstandingBalance: number;
  status: InstallmentStatus;
  overdue: boolean;
  dueDate: string;
  createdAt: string;
  updatedAt: string;
}

export interface SaleResponse {
  id: string;
  customerId: string;
  saleDate: string;
  totalAmount: number;
  discountAmount: number;
  paymentDay?: number | null;
  paidAmount: number;
  outstandingBalance: number;
  financialStatus: SaleFinancialStatus;
  notes: string | null;
  status: SaleStatus;
  cancelledAt: string | null;
  createdAt: string;
  updatedAt: string;
  items: SaleItemResponse[];
  installments: InstallmentResponse[];
}

export interface UpdateInstallmentDueDateRequest {
  dueDate: string;
}

export interface UpdateInstallmentScheduleRequest {
  firstDueDate: string;
  paymentDay: number;
}

export interface CreatePaymentRequest {
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
}

export interface PaymentActionRequest {
  notes?: string | null;
}

export interface PaymentResponse {
  id: string;
  installmentId: string;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate: string;
  status: PaymentStatus;
  transactionReference: string | null;
  notes: string | null;
  createdAt: string;
}

export interface ReminderAttachmentRequest {
  fileName: string;
  fileUrl: string;
  fileType: string;
  fileSize: number;
}

export interface ReminderAttachmentResponse {
  id: string;
  fileName: string;
  fileUrl: string;
  fileType: string;
  fileSize: number;
  createdAt: string;
}

export interface ReminderDeliveryResponse {
  id: string;
  attemptNumber: number;
  providerName: string;
  status: NotificationStatus;
  externalMessageId: string | null;
  providerResponse: string | null;
  errorMessage: string | null;
  retryable: boolean;
  attemptedAt: string;
  deliveredAt: string | null;
  readAt: string | null;
}

export interface ReminderResponse {
  id: string;
  customerId: string;
  installmentId: string | null;
  channel: NotificationChannel;
  external: boolean;
  triggerType: ReminderTriggerType;
  status: NotificationStatus;
  message: string;
  scheduledAt: string | null;
  sentAt: string | null;
  deliveredAt: string | null;
  readAt: string | null;
  cancelledAt: string | null;
  externalMessageId: string | null;
  errorMessage: string | null;
  retryCount: number;
  maxRetries: number;
  nextRetryAt: string | null;
  createdAt: string;
  updatedAt: string;
  attachments: ReminderAttachmentResponse[];
  deliveries: ReminderDeliveryResponse[];
}

export interface CreateReminderRequest {
  customerId: string;
  installmentId?: string | null;
  channel?: NotificationChannel | null;
  message: string;
  scheduledAt?: string | null;
  attachments?: ReminderAttachmentRequest[];
  sendImmediately: boolean;
}

export interface UpdateReminderRequest {
  message: string;
  scheduledAt?: string | null;
  attachments?: ReminderAttachmentRequest[];
  channel?: NotificationChannel | null;
}

export interface MarkReminderSentRequest {
  notes?: string | null;
}

export interface AutomaticReminderGenerationResponse {
  generatedCount: number;
}

export interface CompanySettingsResponse {
  id: string;
  companyId: string;
  automaticRemindersEnabled: boolean;
  reminderDaysBefore: number;
  reminderDaysAfter: number;
  maxRemindersPerInstallment: number;
  minimumReminderIntervalDays: number;
  timezone: string;
  defaultReminderChannel: NotificationChannel;
  createdAt: string;
  updatedAt: string;
}

export interface UpdateCompanySettingsRequest {
  automaticRemindersEnabled: boolean;
  reminderDaysBefore: number;
  reminderDaysAfter: number;
  maxRemindersPerInstallment: number;
  minimumReminderIntervalDays: number;
  timezone: string;
  defaultReminderChannel: NotificationChannel;
}

export interface ConnectWhatsAppRequest {
  wabaId: string;
  phoneNumberId: string;
  displayPhoneNumber?: string | null;
  accessToken: string;
  tokenExpiresAt?: string | null;
}

export interface RotateWhatsAppTokenRequest {
  accessToken: string;
  tokenExpiresAt?: string | null;
}

export interface WhatsAppIntegrationResponse {
  id: string;
  wabaId: string;
  phoneNumberId: string;
  displayPhoneNumber: string | null;
  status: WhatsAppIntegrationStatus;
  tokenConfigured: boolean;
  tokenExpiresAt: string | null;
  tokenStatus: string | null;
  verifiedAt: string | null;
  lastError: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface WhatsAppSetupInstructionsResponse {
  webhookCallbackPath: string;
  apiVersion: string;
  embeddedSignupAppId: string;
  embeddedSignupConfigId: string;
  connected: boolean;
  connectionStatus: string;
  requiredPermissions: string[];
  steps: string[];
}

export interface FinancialSummaryResponse {
  confirmedSalesCount: number;
  draftSalesCount: number;
  cancelledSalesCount: number;
  totalSalesAmount: number;
  confirmedPaymentsCount: number;
  totalReceivedPayments: number;
  totalOutstandingBalance: number;
  overdueInstallmentsCount: number;
  overdueAmount: number;
}

export interface OverdueInstallmentResponse {
  installmentId: string;
  saleId: string;
  customerId: string;
  customerName: string;
  installmentNumber: number;
  dueDate: string;
  daysOverdue: number;
  amount: number;
  paidAmount: number;
  outstandingBalance: number;
  status: InstallmentStatus;
}

export interface MonthlyFinancialReportItemResponse {
  year: number;
  month: number;
  yearMonth: string;
  salesCount: number;
  totalSalesAmount: number;
  receivedPaymentsCount: number;
  totalReceivedAmount: number;
  scheduledInstallmentsAmount: number;
  outstandingInstallmentsAmount: number;
}

export interface MonthlyFinancialReportResponse {
  year: number;
  annualSalesAmount: number;
  annualReceivedAmount: number;
  months: MonthlyFinancialReportItemResponse[];
}

export interface InventoryReportItemResponse {
  productId: string;
  name: string;
  quantity: number;
  unitPrice: number;
  totalValue: number;
  stockStatus: string;
}

export interface InventoryReportResponse {
  totalProducts: number;
  totalUnitsInStock: number;
  totalInventoryValue: number;
  outOfStockCount: number;
  lowStockCount: number;
  lowStockThreshold: number;
  products: InventoryReportItemResponse[];
}

export interface CustomerFinancialHistoryResponse {
  customerId: string;
  customerName: string;
  customerCpf: string;
  deleted: boolean;
  confirmedSalesCount: number;
  cancelledSalesCount: number;
  totalSalesAmount: number;
  totalPaidAmount: number;
  totalOutstandingBalance: number;
  overdueInstallmentsCount: number;
  overdueAmount: number;
  sales: SaleResponse[];
  payments: PaymentResponse[];
}

export interface DesktopSetupStatusResponse {
  initialized: boolean;
  appVersion: string;
  schemaVersion: string;
  databaseFileName: string;
}

export interface DesktopFirstRunSetupRequest {
  taxIdentifier: string;
  name: string;
  email: string;
  phone?: string | null;
  address?: AddressDto | null;
  accountEmail: string;
  accountPassword: string;
  timezone?: string | null;
}

export interface BackupInfoResponse {
  fileName: string;
  filePath: string;
  fileSizeBytes: number;
  createdAt: string;
  appVersion: string;
  schemaVersion: string;
  tableCounts: Record<string, number>;
  compatible: boolean;
  compatibilityNote: string;
}

export interface StageRestoreResponse {
  safetyBackupPath: string;
  stagedFileName: string;
  backup: BackupInfoResponse;
}

export interface ReservationItemResponse {
  id: string;
  productId: string;
  productName: string;
  quantity: number;
  unitPrice: number;
}

export interface ReservationPaymentResponse {
  id: string;
  reservationId: string;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate: string;
  status: PaymentStatus;
  transactionReference: string | null;
  notes: string | null;
  createdAt: string;
}

export interface ReservationResponse {
  id: string;
  customerId: string;
  customerName: string;
  customerCpf: string | null;
  customerPhoto: string | null;
  reservationDate: string;
  expectedDeliveryDate: string | null;
  totalAmount: number;
  paidAmount: number;
  outstandingBalance: number;
  paymentCompletionPercentage: number;
  confirmedPaymentsCount: number;
  status: ReservationStatus;
  notes: string | null;
  deliveredAt: string | null;
  cancelledAt: string | null;
  createdAt: string;
  updatedAt: string;
  items: ReservationItemResponse[];
  payments: ReservationPaymentResponse[];
}

export interface ReservationSummaryResponse {
  totalReservationsCount: number;
  activeReservationsCount: number;
  pendingCount: number;
  partiallyPaidCount: number;
  fullyPaidCount: number;
  deliveredCount: number;
  cancelledCount: number;
  totalAgreedAmount: number;
  totalReceivedAmount: number;
  totalOutstandingAmount: number;
}

export interface CreateReservationItemRequest {
  productId: string;
  quantity: number;
}

export interface CreateReservationRequest {
  customerId: string;
  items: CreateReservationItemRequest[];
  reservationDate?: string | null;
  expectedDeliveryDate?: string | null;
  totalAmount: number;
  notes?: string | null;
}

export interface UpdateReservationRequest {
  expectedDeliveryDate?: string | null;
  totalAmount?: number | null;
  notes?: string | null;
}

export interface CreateReservationPaymentRequest {
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
}

export interface ReservationPaymentActionRequest {
  notes?: string | null;
}
