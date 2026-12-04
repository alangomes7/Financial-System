import { describe, expect, it } from "vitest";
import { AuthenticatedAccount } from "./auth";
import { canManageMasterData, isCompanyAccount, isSystemAdministrator } from "./permissions";

const companyAccount: AuthenticatedAccount = {
  id: "acc-1",
  accountType: "COMPANY",
  companyId: "comp-1",
  displayName: "Empresa Alpha",
  email: "empresa@alpha.com.br",
};

const adminAccount: AuthenticatedAccount = {
  id: "acc-admin",
  accountType: "SYSTEM_ADMINISTRATOR",
  companyId: null,
  displayName: "Admin Plataforma",
  email: "admin@plataforma.com.br",
};

describe("account-type permissions", () => {
  it("recognizes COMPANY accounts for operational master data and blocks SYSTEM_ADMINISTRATOR", () => {
    expect(isCompanyAccount(companyAccount)).toBe(true);
    expect(canManageMasterData(companyAccount)).toBe(true);
    expect(isSystemAdministrator(companyAccount)).toBe(false);

    expect(isSystemAdministrator(adminAccount)).toBe(true);
    expect(isCompanyAccount(adminAccount)).toBe(false);
    expect(canManageMasterData(adminAccount)).toBe(false);

    expect(isCompanyAccount({ ...companyAccount, companyId: null })).toBe(false);
    expect(canManageMasterData(undefined)).toBe(false);
    expect(canManageMasterData(null)).toBe(false);
  });
});
