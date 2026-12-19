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
  cnpj?: string | null;
  cpf?: string | null;
  ctfNumber?: string | null;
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
  taxIdentifier?: string | null;
  cnpj?: string | null;
  cpf?: string | null;
  ctfNumber?: string | null;
  name: string;
  email: string;
  phone?: string | null;
  address?: CompanyAddressDto | null;
  accountEmail: string;
  accountPassword: string;
}

export interface UpdateCompanyRequest {
  taxIdentifier?: string | null;
  cnpj?: string | null;
  cpf?: string | null;
  ctfNumber?: string | null;
  name: string;
  email: string;
  phone?: string | null;
  address?: CompanyAddressDto | null;
}

export type CustomerType = "INDIVIDUAL" | "COMPANY";

export interface CustomerResponse {
  id: string;
  cpf: string;
  customerType?: CustomerType;
  documentNumber?: string;
  name: string;
  photo: string | null;
  whatsapp: string | null;
  address: CustomerAddressDto | null;
  active?: boolean;
  deletedAt?: string | null;
  hasHistoricalRecords?: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCustomerRequest {
  cpf: string;
  customerType?: CustomerType;
  documentNumber?: string;
  name: string;
  photo?: string | null;
  whatsapp?: string | null;
  address?: CustomerAddressDto | null;
}

export interface UpdateCustomerRequest {
  cpf: string;
  customerType?: CustomerType;
  documentNumber?: string;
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
  active?: boolean;
  deletedAt?: string | null;
  hasHistoricalRecords?: boolean;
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
  unitPrice?: number;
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
  saleNumber?: number | null;
  installmentNumber: number;
  totalInstallments?: number | null;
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
  saleNumber?: number | null;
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
  carryForwardUnderpayment?: boolean;
}

export interface UpdatePaymentRequest {
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  carryForwardUnderpayment?: boolean;
}

export interface PaymentActionRequest {
  notes?: string | null;
}

export interface PaymentResponse {
  id: string;
  installmentId: string;
  saleId?: string | null;
  saleNumber?: number | null;
  installmentNumber?: number | null;
  totalInstallments?: number | null;
  paymentNumber?: number | null;
  expectedPayments?: number | null;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate: string;
  status: PaymentStatus;
  transactionReference: string | null;
  notes: string | null;
  createdAt: string;
}

export interface CompanySettingsResponse {
  id: string;
  companyId: string;
  timezone: string;
  hasLogo?: boolean;
  logoUrl?: string | null;
  brandPrimaryColor?: string | null;
  brandSecondaryColor?: string | null;
  brandAccentColor?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface UpdateCompanyBrandingRequest {
  brandPrimaryColor?: string | null;
  brandSecondaryColor?: string | null;
  brandAccentColor?: string | null;
}

export interface UpdateCompanySettingsRequest {
  timezone: string;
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
  saleNumber?: number | null;
  customerId: string;
  customerName: string;
  installmentNumber: number;
  totalInstallments?: number | null;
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

export type FinancialSourceType = "SALE" | "RESERVATION";
export type CustomerCreditStatus = "AVAILABLE" | "PARTIALLY_CONSUMED" | "CONSUMED" | "REVERSED";
export type CustomerDebitStatus = "OPEN" | "PARTIALLY_PAID" | "SETTLED" | "REVERSED";
export type ReconciliationAdjustmentType =
  | "OVERPAYMENT_APPLIED"
  | "UNDERPAYMENT_CARRY_FORWARD"
  | "CREDIT_GENERATED"
  | "CREDIT_UPDATED"
  | "CREDIT_REVERSED"
  | "CREDIT_APPLIED"
  | "DEBIT_GENERATED"
  | "DEBIT_UPDATED"
  | "DEBIT_SETTLED"
  | "DEBIT_REVERSED";

export interface CustomerCreditResponse {
  id: string;
  customerId: string;
  sourceType: FinancialSourceType;
  sourceId: string;
  originalAmount: number;
  availableAmount: number;
  consumedAmount: number;
  status: CustomerCreditStatus;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CustomerDebitResponse {
  id: string;
  customerId: string;
  sourceType: FinancialSourceType;
  sourceId: string;
  originalAmount: number;
  paidAmount: number;
  remainingBalance: number;
  status: CustomerDebitStatus;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PaymentReconciliationAdjustmentResponse {
  id: string;
  customerId: string;
  sourceType: FinancialSourceType;
  sourceId: string;
  paymentId: string | null;
  installmentId: string | null;
  adjustmentType: ReconciliationAdjustmentType;
  amount: number;
  description: string | null;
  createdAt: string;
}

export interface CustomerReconciliationSummaryResponse {
  customerId: string;
  totalAvailableCredits: number;
  totalOutstandingDebits: number;
  credits: CustomerCreditResponse[];
  debits: CustomerDebitResponse[];
  adjustments: PaymentReconciliationAdjustmentResponse[];
}

export interface ApplyCustomerCreditRequest {
  targetType: FinancialSourceType;
  targetId: string;
  targetInstallmentId?: string | null;
  amount: number;
  notes?: string | null;
}

export interface SettleCustomerDebitRequest {
  amount: number;
  notes?: string | null;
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
  totalAvailableCredits?: number;
  totalOutstandingDebits?: number;
  credits?: CustomerCreditResponse[];
  debits?: CustomerDebitResponse[];
  reconciliationAdjustments?: PaymentReconciliationAdjustmentResponse[];
}

export interface DesktopSetupStatusResponse {
  initialized: boolean;
  appVersion: string;
  schemaVersion: string;
  databaseFileName: string;
}

export interface DesktopFirstRunSetupRequest {
  taxIdentifier?: string | null;
  cnpj?: string | null;
  cpf?: string | null;
  ctfNumber?: string | null;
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
  encrypted?: boolean;
  attachmentCount?: number;
}

export interface BackupScheduleConfig {
  enabled: boolean;
  frequency: "DAILY" | "WEEKLY" | "MONTHLY";
  destinationDir?: string | null;
  retentionCount: number;
  lastAutoBackupAt?: string | null;
  lastStatus?: string | null;
  lastError?: string | null;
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

export interface ReservationInstallmentResponse {
  id: string;
  reservationId: string;
  reservationNumber?: number | null;
  installmentNumber: number;
  totalInstallments?: number | null;
  amount: number;
  paidAmount: number;
  outstandingBalance: number;
  status: InstallmentStatus;
  dueDate: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ReservationPaymentResponse {
  id: string;
  reservationId: string;
  reservationNumber?: number | null;
  reservationInstallmentId?: string | null;
  installmentNumber?: number | null;
  totalInstallments?: number | null;
  paymentNumber?: number | null;
  expectedPayments?: number | null;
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
  reservationNumber?: number | null;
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
  installments?: ReservationInstallmentResponse[];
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
  installmentCount?: number | null;
  firstDueDate?: string | null;
  paymentDay?: number | null;
}

export interface AddReservationInstallmentRequest {
  amount: number;
  dueDate?: string | null;
}

export interface UpdateReservationRequest {
  expectedDeliveryDate?: string | null;
  totalAmount?: number | null;
  notes?: string | null;
}

export interface CreateReservationPaymentRequest {
  reservationInstallmentId?: string | null;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  carryForwardUnderpayment?: boolean;
}

export interface UpdateReservationPaymentRequest {
  reservationInstallmentId?: string | null;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  carryForwardUnderpayment?: boolean;
}

export interface ReservationPaymentActionRequest {
  notes?: string | null;
}
