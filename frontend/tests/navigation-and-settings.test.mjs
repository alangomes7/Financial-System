import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import {
  ADMIN_NAV_ITEMS,
  COMPANY_NAV_ITEMS,
  getNavItemsForRole,
  hasActiveDescendant,
  isHrefActive,
} from "../src/lib/navigation.ts";

test("access credentials lives under Settings navigation for both company and system admin roles", () => {
  const companySettings = COMPANY_NAV_ITEMS.find((item) => item.id === "settings");
  assert.ok(companySettings, "Company nav should include Settings");
  const companyCreds = companySettings.children?.find((c) => c.id === "settings-credentials");
  assert.ok(companyCreds, "Settings should include Access Credentials item");
  assert.equal(companyCreds.href, "/settings?tab=credentials");

  // Ensure no top-level navbar item outside Settings exposes credentials
  const nonSettingsItems = COMPANY_NAV_ITEMS.filter((item) => item.id !== "settings");
  for (const item of nonSettingsItems) {
    assert.notEqual(item.labelKey, "loginCredentials");
    for (const child of item.children ?? []) {
      assert.notEqual(child.labelKey, "loginCredentials");
    }
  }

  const adminItems = getNavItemsForRole("SYSTEM_ADMIN");
  const adminSettings = ADMIN_NAV_ITEMS.find((item) => item.id === "admin-settings");
  assert.ok(adminSettings, "Admin nav should include Settings");
  assert.equal(adminItems.some((i) => i.id === "admin-settings"), true);
  assert.equal(
    adminSettings.children?.some((c) => c.href === "/settings?tab=credentials"),
    true
  );

  // Active route detection highlights Settings -> Access Credentials when on /settings?tab=credentials
  assert.equal(
    isHrefActive("/settings?tab=credentials", "/settings", "tab=credentials"),
    true
  );
  assert.equal(
    hasActiveDescendant(companySettings, "/settings", "tab=credentials"),
    true
  );
});

test("TopBar and SidebarDrawer do not render standalone access credentials triggers", () => {
  const topBarSrc = fs.readFileSync(
    path.resolve("src/components/layout/TopBar.tsx"),
    "utf8"
  );
  const sidebarSrc = fs.readFileSync(
    path.resolve("src/components/layout/SidebarDrawer.tsx"),
    "utf8"
  );
  const appShellSrc = fs.readFileSync(
    path.resolve("src/components/layout/AppShell.tsx"),
    "utf8"
  );
  const settingsPageSrc = fs.readFileSync(
    path.resolve("src/app/settings/page.tsx"),
    "utf8"
  );

  assert.equal(topBarSrc.includes("onOpenCredentials"), false);
  assert.equal(topBarSrc.includes("myCredentialsAction"), false);
  assert.equal(sidebarSrc.includes("onOpenCredentials"), false);
  assert.equal(sidebarSrc.includes("myCredentialsAction"), false);
  assert.equal(appShellSrc.includes("UpdateOwnCredentialsModal"), false);

  // Settings page hosts the Access Credentials tab and form
  assert.equal(settingsPageSrc.includes('switchTab("credentials")'), true);
  assert.equal(settingsPageSrc.includes("OwnCredentialsFormFields"), true);
});
