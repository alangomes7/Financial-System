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
  | "Building2"
  | "Shield";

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
        id: "commercial-sales",
        labelKey: "sales",
        icon: "ShoppingCart",
        href: "/sales",
        children: [
          { id: "sales-all", labelKey: "allSales", href: "/sales" },
          { id: "sales-new", labelKey: "newSale", href: "/sales/new" },
          { id: "sales-draft", labelKey: "draftSales", href: "/sales?status=DRAFT" },
          { id: "sales-confirmed", labelKey: "confirmedSales", href: "/sales?status=CONFIRMED" },
          { id: "sales-cancelled", labelKey: "cancelledSales", href: "/sales?status=CANCELLED" },
        ],
      },
      {
        id: "commercial-reservations",
        labelKey: "reservations",
        icon: "BookmarkCheck",
        href: "/reservations",
        children: [
          { id: "reservations-all", labelKey: "allReservations", href: "/reservations" },
          { id: "reservations-pending", labelKey: "pendingReservations", href: "/reservations?status=PENDING" },
          { id: "reservations-partial", labelKey: "partiallyPaidReservations", href: "/reservations?status=PARTIALLY_PAID" },
          { id: "reservations-paid", labelKey: "fullyPaidReservations", href: "/reservations?status=FULLY_PAID" },
          { id: "reservations-delivered", labelKey: "deliveredReservations", href: "/reservations?status=DELIVERED" },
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
    id: "communication",
    labelKey: "communication",
    icon: "MessageSquare",
    children: [
      {
        id: "comm-reminders",
        labelKey: "reminders",
        icon: "BellRing",
        href: "/reminders",
        children: [
          { id: "rem-all", labelKey: "allReminders", href: "/reminders" },
          { id: "rem-new", labelKey: "newReminder", href: "/reminders?action=new" },
          { id: "rem-pending", labelKey: "pendingReminders", href: "/reminders?status=PENDING" },
          { id: "rem-failed", labelKey: "failedReminders", href: "/reminders?status=FAILED" },
        ],
      },
      {
        id: "comm-whatsapp",
        labelKey: "whatsapp",
        icon: "MessageCircle",
        href: "/settings?tab=whatsapp",
        children: [
          { id: "wa-conn", labelKey: "whatsappConnection", href: "/settings?tab=whatsapp" },
          { id: "wa-setup", labelKey: "whatsappSetup", href: "/settings?tab=whatsapp#setup" },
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
      { id: "settings-profile", labelKey: "companyProfile", href: "/settings?tab=profile" },
      { id: "settings-reminders", labelKey: "reminderRules", href: "/settings?tab=reminders" },
      { id: "settings-whatsapp", labelKey: "whatsappIntegration", href: "/settings?tab=whatsapp" },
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
