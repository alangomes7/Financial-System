import type { AccountType } from "@/types/api";
import type { Translations } from "./translations/en";

export type NavIconName =
  | "LayoutDashboard"
  | "Briefcase"
  | "Users"
  | "ShoppingCart"
  | "BookmarkCheck"
  | "Package"
  | "Boxes"
  | "Wallet"
  | "CalendarClock"
  | "CreditCard"
  | "MessageSquare"
  | "BellRing"
  | "MessageCircle"
  | "Settings"
  | "FileText"
  | "Building2"
  | "Shield"
  | "KeyRound";

export type NavLabelKey = keyof Translations["nav"];

export interface NavItem {
  id: string;
  labelKey: NavLabelKey;
  icon?: NavIconName;
  href?: string;
  children?: NavItem[];
}

export const COMPANY_NAV_ITEMS: NavItem[] = [
  {
    id: "overview",
    labelKey: "overview",
    icon: "LayoutDashboard",
    href: "/dashboard",
    children: [
      { id: "overview-summary", labelKey: "financialSummary", href: "/dashboard" },
      { id: "overview-upcoming", labelKey: "upcomingPayments", href: "/dashboard#upcoming-payments" },
      { id: "overview-monthly", labelKey: "monthlyReport", href: "/dashboard#monthly-report" },
      { id: "overview-overdue", labelKey: "overdueWatch", href: "/dashboard#overdue" },
      { id: "overview-inventory", labelKey: "inventoryHealth", href: "/dashboard#inventory-health" },
    ],
  },
  {
    id: "commercial",
    labelKey: "commercial",
    icon: "Briefcase",
    children: [
      {
        id: "commercial-customers",
        labelKey: "customers",
        icon: "Users",
        href: "/customers",
        children: [
          { id: "customers-all", labelKey: "allCustomers", href: "/customers" },
          { id: "customers-new", labelKey: "newCustomer", href: "/customers?action=new" },
        ],
      },
      {
        id: "commercial-reservations",
        labelKey: "reservations",
        icon: "BookmarkCheck",
        href: "/reservations",
        children: [
          { id: "reservations-all", labelKey: "allReservations", href: "/reservations" },
          { id: "reservations-stage", labelKey: "pendingReservations", href: "/reservations?view=reservations" },
          { id: "reservations-confirmed", labelKey: "confirmedSales", href: "/reservations?status=CONFIRMED" },
          { id: "reservations-salles", labelKey: "salles", href: "/reservations?view=salles" },
          { id: "reservations-cancelled", labelKey: "cancelledSales", href: "/reservations?status=CANCELLED" },
        ],
      },
    ],
  },
  {
    id: "catalog",
    labelKey: "catalog",
    icon: "Package",
    children: [
      {
        id: "catalog-products",
        labelKey: "products",
        icon: "Package",
        href: "/products",
        children: [
          { id: "products-all", labelKey: "productCatalog", href: "/products" },
          { id: "products-new", labelKey: "newProduct", href: "/products?action=new" },
        ],
      },
      {
        id: "catalog-inventory",
        labelKey: "inventory",
        icon: "Boxes",
        href: "/inventory",
        children: [
          { id: "inventory-movements", labelKey: "stockMovements", href: "/inventory" },
          { id: "inventory-record", labelKey: "recordMovement", href: "/inventory?action=new" },
          { id: "inventory-report", labelKey: "lowStockReport", href: "/inventory?tab=report" },
        ],
      },
    ],
  },
  {
    id: "finance",
    labelKey: "finance",
    icon: "Wallet",
    children: [
      {
        id: "finance-installments",
        labelKey: "installments",
        icon: "CalendarClock",
        href: "/installments",
        children: [
          { id: "inst-all", labelKey: "allInstallments", href: "/installments" },
          { id: "inst-overdue", labelKey: "overdueInstallments", href: "/installments?overdueOnly=true" },
          { id: "inst-pending", labelKey: "pendingInstallments", href: "/installments?status=PENDING" },
          { id: "inst-partial", labelKey: "partiallyPaidInstallments", href: "/installments?status=PARTIALLY_PAID" },
          { id: "inst-paid", labelKey: "paidInstallments", href: "/installments?status=PAID" },
        ],
      },
      {
        id: "finance-payments",
        labelKey: "payments",
        icon: "CreditCard",
        href: "/payments",
        children: [
          { id: "pay-all", labelKey: "allPayments", href: "/payments" },
          { id: "pay-pix", labelKey: "pixPayments", href: "/payments?paymentMethod=PIX" },
          { id: "pay-card", labelKey: "cardPayments", href: "/payments?paymentMethod=CREDIT_CARD" },
          { id: "pay-cash", labelKey: "cashPayments", href: "/payments?paymentMethod=CASH" },
        ],
      },
    ],
  },
  {
    id: "settings",
    labelKey: "settings",
    icon: "Settings",
    href: "/settings",
    children: [
      { id: "settings-profile", labelKey: "companyProfile", icon: "Building2", href: "/company-profile" },
      { id: "settings-credentials", labelKey: "loginCredentials", icon: "KeyRound", href: "/settings?tab=credentials" },
      { id: "settings-branding", labelKey: "brandingPdf", icon: "FileText", href: "/settings?tab=branding" },
    ],
  },
];

export const ADMIN_NAV_ITEMS: NavItem[] = [
  {
    id: "platform",
    labelKey: "platform",
    icon: "Shield",
    href: "/admin/companies",
    children: [
      {
        id: "admin-companies",
        labelKey: "companies",
        icon: "Building2",
        href: "/admin/companies",
        children: [
          { id: "companies-all", labelKey: "allCompanies", href: "/admin/companies" },
          { id: "companies-active", labelKey: "activeCompanies", href: "/admin/companies?status=ACTIVE" },
          { id: "companies-inactive", labelKey: "inactiveCompanies", href: "/admin/companies?status=INACTIVE" },
          { id: "companies-new", labelKey: "registerCompany", href: "/admin/companies?action=new" },
        ],
      },
    ],
  },
  {
    id: "admin-settings",
    labelKey: "settings",
    icon: "Settings",
    href: "/settings?tab=credentials",
    children: [
      { id: "admin-settings-credentials", labelKey: "loginCredentials", icon: "KeyRound", href: "/settings?tab=credentials" },
    ],
  },
];

export function getNavItemsForRole(accountType: AccountType | undefined): NavItem[] {
  if (accountType === "SYSTEM_ADMIN") return ADMIN_NAV_ITEMS;
  return COMPANY_NAV_ITEMS;
}

export function isHrefActive(
  href: string | undefined,
  pathname: string,
  searchParamsString: string
): boolean {
  if (!href) return false;
  const cleanHref = href.split("#")[0];
  const [targetPath, targetQuery] = cleanHref.split("?");

  if (!targetQuery) {
    if (targetPath === "/dashboard") return pathname === "/dashboard";
    if (pathname === targetPath) {
      return searchParamsString === "";
    }
    return pathname.startsWith(`${targetPath}/`);
  }

  if (pathname !== targetPath) return false;
  const currentParams = new URLSearchParams(searchParamsString);
  const targetParams = new URLSearchParams(targetQuery);
  for (const [k, v] of targetParams.entries()) {
    if (currentParams.get(k) !== v) return false;
  }
  return true;
}

export function hasActiveDescendant(
  item: NavItem,
  pathname: string,
  searchParamsString: string
): boolean {
  if (item.href) {
    const targetPath = item.href.split("#")[0].split("?")[0];
    if (pathname === targetPath || pathname.startsWith(`${targetPath}/`)) {
      if (!item.children || item.children.length === 0) {
        return true;
      }
    }
  }
  if (isHrefActive(item.href, pathname, searchParamsString)) {
    return true;
  }
  if (!item.children) return false;
  return item.children.some((child) =>
    hasActiveDescendant(child, pathname, searchParamsString)
  );
}
