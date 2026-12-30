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

export type UpcomingPaymentStatus =
  | "UPCOMING"
  | "DUE_TODAY"
  | "OVERDUE"
  | "PARTIALLY_PAID"
  | "PAID";

export interface UpcomingPaymentItemResponse {
  installmentId: string;
  saleId: string;
  saleNumber: number | null;
  saleName: string | null;
  saleStatus: ReservationStatus;
  saleOrigin: ReservationOrigin;
  customerId: string;
  customerName: string;
  customerWhatsapp: string | null;
  installmentNumber: number;
  totalInstallments: number | null;
  dueDate: string | null;
  originalAmount: number;
  amount: number;
  paidAmount: number;
  outstandingBalance: number;
  installmentStatus: InstallmentStatus;
  paymentStatus: UpcomingPaymentStatus;
  overdue: boolean;
  dueToday: boolean;
  partiallyPaid: boolean;
  daysOverdue: number;
}

export interface UpcomingPaymentsPageResponse {
  items: UpcomingPaymentItemResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  totalOutstandingAmount: number;
  overdueCount: number;
  dueTodayCount: number;
  upcomingCount: number;
  partiallyPaidCount: number;
}

export type PaymentMethod =
  | "PIX"
  | "CASH"
  | "CREDIT_CARD"
  | "DEBIT_CARD"
  | "BANK_TRANSFER"
  | "OTHER";

export type PaymentStatus = "CONFIRMED" | "CANCELLED" | "REFUNDED";

export type PaymentAllocationStrategy = "PROGRESSIVE" | "REGRESSIVE";

export type RemainingBalanceStrategy =
  | "KEEP_ON_INSTALLMENT"
  | "NEXT_INSTALLMENT"
  | "FINAL_INSTALLMENTS";

export interface PaymentAllocationItemResponse {
  installmentId: string;
  installmentNumber: number | null;
  allocatedAmount: number;
  allocationOrder: number;
}

export type ReservationStatus =
  | "PENDING"
  | "CONFIRMED"
  | "SALLE"
  | "CANCELLED";

export type ReservationFinancialStatus =
  | "UNPAID"
  | "PARTIALLY_PAID"
  | "PAID"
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

export interface UpdateOwnCredentialsRequest {
  email: string;
  currentPassword: string;
  newPassword?: string | null;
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
  legalName?: string | null;
  email: string;
  phone: string | null;
  whatsapp?: string | null;
  website?: string | null;
  additionalInformation?: string | null;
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
  legalName?: string | null;
  email: string;
  phone?: string | null;
  whatsapp?: string | null;
  website?: string | null;
  additionalInformation?: string | null;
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
  legalName?: string | null;
  email: string;
  phone?: string | null;
  whatsapp?: string | null;
  website?: string | null;
  additionalInformation?: string | null;
  address?: CompanyAddressDto | null;
}

export interface ResetCompanyCredentialsRequest {
  accountEmail: string;
  accountPassword?: string | null;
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
  reservationId?: string | null;
  saleId?: string | null;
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
  manualAmount?: boolean;
  description?: string | null;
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
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
}

export interface UpdatePaymentRequest {
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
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
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
  allocations?: PaymentAllocationItemResponse[];
  downPayment?: boolean;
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
  logoWidthPt?: number | null;
  logoHeightPt?: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface UpdateCompanyBrandingRequest {
  brandPrimaryColor?: string | null;
  brandSecondaryColor?: string | null;
  brandAccentColor?: string | null;
  logoWidthPt?: number | null;
  logoHeightPt?: number | null;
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
  sales: ReservationResponse[];
  payments: PaymentResponse[];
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
  finalUnitPrice?: number;
}

export type InstallmentConfigurationMode = "EQUAL" | "CUSTOM";

export interface ReservationInstallmentResponse {
  id: string;
  reservationId: string;
  reservationNumber?: number | null;
  installmentNumber: number;
  totalInstallments?: number | null;
  amount: number;
  originalAmount?: number;
  paidAmount: number;
  outstandingBalance: number;
  status: InstallmentStatus;
  dueDate: string | null;
  manualAmount?: boolean;
  description?: string | null;
  createdAt: string;
  updatedAt: string;
}

export type ReservationOrigin = "RESERVATION" | "SALLE";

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
  reservationStatus?: ReservationStatus | null;
  reservationOrigin?: ReservationOrigin | null;
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
  allocations?: PaymentAllocationItemResponse[];
  downPayment?: boolean;
}

export interface ReservationStatusHistoryResponse {
  id: string;
  fromStatus: ReservationStatus | null;
  toStatus: ReservationStatus;
  changedBy: string | null;
  reason: string | null;
  changedAt: string;
}

export interface UpdateReservationStatusRequest {
  status: ReservationStatus;
  reason?: string | null;
  password?: string | null;
}

export interface ReservationResponse {
  id: string;
  reservationNumber?: number | null;
  legacySaleNumber?: number | null;
  customerId: string;
  customerName: string;
  customerCpf: string | null;
  customerPhoto: string | null;
  reservationDate: string;
  expectedDeliveryDate: string | null;
  totalAmount: number;
  discountAmount?: number;
  paymentDay?: number | null;
  paidAmount: number;
  outstandingBalance: number;
  paymentCompletionPercentage: number;
  confirmedPaymentsCount: number;
  status: ReservationStatus;
  origin?: ReservationOrigin;
  financialStatus?: ReservationFinancialStatus;
  allowedTransitions?: ReservationStatus[];
  stockAllocated?: boolean;
  notes: string | null;
  confirmedAt?: string | null;
  salleAt?: string | null;
  deliveredAt?: string | null;
  cancelledAt: string | null;
  createdAt: string;
  updatedAt: string;
  items: ReservationItemResponse[];
  installments?: ReservationInstallmentResponse[];
  payments: ReservationPaymentResponse[];
  statusHistory?: ReservationStatusHistoryResponse[];
  saleName?: string | null;
  customName?: boolean;
  installmentConfigurationMode?: InstallmentConfigurationMode;
}

export interface ReservationSummaryResponse {
  totalReservationsCount: number;
  activeReservationsCount: number;
  pendingCount: number;
  confirmedCount: number;
  salleCount: number;
  cancelledCount: number;
  totalAgreedAmount: number;
  totalReceivedAmount: number;
  totalOutstandingAmount: number;
}

export interface CreateReservationItemRequest {
  productId: string;
  quantity: number;
  finalUnitPrice?: number;
}

export interface ReservationInstallmentInputRequest {
  id?: string | null;
  amount?: number | null;
  manualAmount?: boolean;
  dueDate?: string | null;
  description?: string | null;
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
  initialStatus?: "PENDING" | "SALLE";
  installmentConfigurationMode?: InstallmentConfigurationMode | null;
  installments?: ReservationInstallmentInputRequest[] | null;
  downPaymentAmount?: number | null;
  downPaymentMethod?: PaymentMethod | null;
  downPaymentDate?: string | null;
  downPaymentTransactionReference?: string | null;
  downPaymentNotes?: string | null;
  clientRequestId?: string | null;
}

export interface AddReservationInstallmentRequest {
  amount: number;
  dueDate?: string | null;
  description?: string | null;
  manualAmount?: boolean;
}

export interface UpdateReservationInstallmentScheduleRequest {
  mode: InstallmentConfigurationMode;
  installmentCount?: number | null;
  firstDueDate?: string | null;
  installmentIntervalDays?: number | null;
  paymentDay?: number | null;
  installments?: ReservationInstallmentInputRequest[] | null;
  downPaymentAmount?: number | null;
  downPaymentMethod?: PaymentMethod | null;
  downPaymentDate?: string | null;
  downPaymentTransactionReference?: string | null;
  downPaymentNotes?: string | null;
}

export interface UpdateReservationItemPriceRequest {
  id: string;
  finalUnitPrice: number;
}

export interface UpdateReservationRequest {
  expectedDeliveryDate?: string | null;
  totalAmount?: number | null;
  notes?: string | null;
  downPaymentAmount?: number | null;
  downPaymentMethod?: PaymentMethod | null;
  downPaymentDate?: string | null;
  downPaymentTransactionReference?: string | null;
  downPaymentNotes?: string | null;
  installmentSchedule?: UpdateReservationInstallmentScheduleRequest | null;
  items?: UpdateReservationItemPriceRequest[] | null;
}

export interface CreateReservationPaymentRequest {
  reservationInstallmentId?: string | null;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
}

export interface UpdateReservationPaymentRequest {
  reservationInstallmentId?: string | null;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate?: string | null;
  transactionReference?: string | null;
  notes?: string | null;
  allocationStrategy?: PaymentAllocationStrategy | null;
  remainingBalanceStrategy?: RemainingBalanceStrategy | null;
}

export interface ReservationPaymentActionRequest {
  notes?: string | null;
}

export type PdfElementType =
  | "TEXT"
  | "LOGO"
  | "IMAGE"
  | "RECTANGLE"
  | "CIRCLE"
  | "LINE";

export type PdfFontFamily = "HELVETICA" | "TIMES_ROMAN" | "COURIER";
export type PdfTextAlign = "LEFT" | "CENTER" | "RIGHT" | "JUSTIFY";
export type PdfVerticalAlign = "TOP" | "MIDDLE" | "BOTTOM";
export type PdfStrokeStyle = "SOLID" | "DASHED" | "DOTTED";
export type PdfLineDirection = "HORIZONTAL" | "VERTICAL" | "DIAGONAL";
export type PdfObjectFit = "CONTAIN" | "COVER" | "FILL";
export type PdfPageSize = "A4" | "LETTER" | "LEGAL";
export type PdfPageOrientation = "PORTRAIT" | "LANDSCAPE";

export interface PdfCanvasElement {
  id: string;
  type: PdfElementType;
  name?: string | null;
  x: number;
  y: number;
  width: number;
  height: number;
  rotation?: number | null;
  zIndex?: number | null;
  opacity?: number | null;
  locked?: boolean | null;
  visible?: boolean | null;
  groupId?: string | null;
  // Text
  content?: string | null;
  fontFamily?: PdfFontFamily | null;
  fontSize?: number | null;
  bold?: boolean | null;
  italic?: boolean | null;
  underline?: boolean | null;
  textAlign?: PdfTextAlign | null;
  verticalAlign?: PdfVerticalAlign | null;
  textColor?: string | null;
  lineHeight?: number | null;
  letterSpacing?: number | null;
  // Box / Shape / Shadow
  backgroundColor?: string | null;
  borderColor?: string | null;
  borderWidth?: number | null;
  borderStyle?: PdfStrokeStyle | null;
  borderRadius?: number | null;
  paddingTop?: number | null;
  paddingRight?: number | null;
  paddingBottom?: number | null;
  paddingLeft?: number | null;
  shadowEnabled?: boolean | null;
  shadowColor?: string | null;
  shadowOffsetX?: number | null;
  shadowOffsetY?: number | null;
  shadowBlur?: number | null;
  shadowOpacity?: number | null;
  // Line
  lineDirection?: PdfLineDirection | null;
  strokeColor?: string | null;
  strokeWidth?: number | null;
  strokeStyle?: PdfStrokeStyle | null;
  // Image / Logo
  assetId?: string | null;
  preserveAspectRatio?: boolean | null;
  objectFit?: PdfObjectFit | null;
  cropX?: number | null;
  cropY?: number | null;
  cropWidth?: number | null;
  cropHeight?: number | null;
}

export interface PdfDesignDocument {
  version: number;
  width: number;
  height: number;
  marginTop?: number | null;
  marginRight?: number | null;
  marginBottom?: number | null;
  marginLeft?: number | null;
  backgroundColor?: string | null;
  backgroundOpacity?: number | null;
  borderTopColor?: string | null;
  borderTopWidth?: number | null;
  borderBottomColor?: string | null;
  borderBottomWidth?: number | null;
  showGrid?: boolean | null;
  gridSize?: number | null;
  elements: PdfCanvasElement[];
}

export interface PdfAssetResponse {
  id: string;
  fileName: string;
  contentType: string;
  fileSize: number;
  widthPx: number | null;
  heightPx: number | null;
  url: string;
  createdAt: string;
}

export interface CompanyPdfSettingsResponse {
  id: string | null;
  companyId: string;
  pageSize: PdfPageSize;
  pageOrientation: PdfPageOrientation;
  headerEnabled: boolean;
  headerDesign: PdfDesignDocument;
  footerEnabled: boolean;
  footerDesign: PdfDesignDocument;
  customized: boolean;
  updatedAt: string | null;
}

export interface UpdateCompanyPdfSettingsRequest {
  pageSize?: PdfPageSize;
  pageOrientation?: PdfPageOrientation;
  headerEnabled?: boolean;
  headerDesign?: PdfDesignDocument;
  footerEnabled?: boolean;
  footerDesign?: PdfDesignDocument;
}
