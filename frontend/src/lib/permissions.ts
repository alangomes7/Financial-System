import type { AuthenticatedAccount } from "./auth";

export function isSystemAdministrator(account: AuthenticatedAccount | null | undefined): boolean {
  return account?.accountType === "SYSTEM_ADMINISTRATOR";
}

export function isCompanyAccount(account: AuthenticatedAccount | null | undefined): boolean {
  return account?.accountType === "COMPANY" && Boolean(account.companyId);
}

export function canManageMasterData(account: AuthenticatedAccount | null | undefined): boolean {
  return isCompanyAccount(account);
}
