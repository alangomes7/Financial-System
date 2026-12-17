"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ArchiveRestore,
  Building2,
  FolderOpen,
  HardDriveDownload,
  KeyRound,
  MessageCircle,
  Settings,
  ShieldCheck,
  Unplug,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { companyApi, desktopBackupApi, settingsApi, whatsappApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import {
  applyStagedDesktopRestore,
  getDesktopEnvironmentInfo,
  isDesktopMode,
  pickBackupOpenPath,
  pickBackupSavePath,
  setDesktopRuntimeConfig,
  type DesktopEnvironmentInfo,
} from "@/lib/desktop-runtime";
import {
  formatAddressLine,
  formatDateTime,
  formatFileSize,
  formatPhone,
  formatTaxId,
  toIsoInstantFromLocalInput,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  BackupInfoResponse,
  CompanyResponse,
  CompanySettingsResponse,
  NotificationChannel,
  WhatsAppIntegrationResponse,
  WhatsAppSetupInstructionsResponse,
} from "@/types/api";

const TIMEZONES = [
  "America/Sao_Paulo",
  "America/Manaus",
  "America/Recife",
  "America/Fortaleza",
  "America/Belem",
  "America/Cuiaba",
  "America/Rio_Branco",
  "UTC",
];

type SettingsTab = "profile" | "reminders" | "whatsapp" | "backup";

function SettingsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();
  const { logout } = useAuth();
  const desktopMode = isDesktopMode();

  const tabParam = searchParams.get("tab") as SettingsTab | null;
  const activeTab: SettingsTab =
    tabParam === "reminders" ||
    tabParam === "whatsapp" ||
    (tabParam === "backup" && desktopMode)
      ? tabParam
      : "profile";

  const [company, setCompany] = useState<CompanyResponse | null>(null);
  const [settings, setSettings] = useState<CompanySettingsResponse | null>(null);
  const [waIntegration, setWaIntegration] = useState<WhatsAppIntegrationResponse | null>(
    null
  );
  const [waSetup, setWaSetup] = useState<WhatsAppSetupInstructionsResponse | null>(null);
  const [loading, setLoading] = useState(true);

  // Reminder rules form
  const [autoEnabled, setAutoEnabled] = useState(true);
  const [daysBefore, setDaysBefore] = useState(3);
  const [daysAfter, setDaysAfter] = useState(3);
  const [maxReminders, setMaxReminders] = useState(5);
  const [minInterval, setMinInterval] = useState(2);
  const [timezone, setTimezone] = useState("America/Sao_Paulo");
  const [defaultReminderChannel, setDefaultReminderChannel] =
    useState<NotificationChannel>("WHATSAPP");
  const [savingSettings, setSavingSettings] = useState(false);

  // WhatsApp forms
  const [wabaId, setWabaId] = useState("");
  const [phoneNumberId, setPhoneNumberId] = useState("");
  const [displayPhone, setDisplayPhone] = useState("");
  const [accessToken, setAccessToken] = useState("");
  const [tokenExpiresAt, setTokenExpiresAt] = useState("");
  const [savingWa, setSavingWa] = useState(false);

  const [rotateOpen, setRotateOpen] = useState(false);
  const [newToken, setNewToken] = useState("");
  const [newTokenExp, setNewTokenExp] = useState("");
  const [rotating, setRotating] = useState(false);

  const [disconnectOpen, setDisconnectOpen] = useState(false);
  const [disconnecting, setDisconnecting] = useState(false);

  // Desktop Backup & Restore
  const [desktopEnv, setDesktopEnv] = useState<DesktopEnvironmentInfo | null>(null);
  const [backups, setBackups] = useState<BackupInfoResponse[]>([]);
  const [creatingBackup, setCreatingBackup] = useState(false);
  const [inspectingBackup, setInspectingBackup] = useState(false);
  const [restoreTarget, setRestoreTarget] = useState<BackupInfoResponse | null>(null);
  const [restoringBackup, setRestoringBackup] = useState(false);

  const loadDesktopBackups = useCallback(async () => {
    if (!desktopMode) return;
    try {
      const [listRes, envRes] = await Promise.all([
        desktopBackupApi.list(),
        getDesktopEnvironmentInfo().catch(() => null),
      ]);
      setBackups(listRes);
      if (envRes) setDesktopEnv(envRes);
    } catch {
      // ignore background backup list errors
    }
  }, [desktopMode]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [compRes, setRes, waRes, setupRes] = await Promise.all([
        companyApi.me(),
        settingsApi.get(),
        whatsappApi.getIntegration().catch((err) => {
          if (err instanceof ApiError && err.status === 404) {
            return null;
          }
          throw err;
        }),
        whatsappApi.setupInstructions(),
      ]);
      setCompany(compRes);
      setSettings(setRes);
      setAutoEnabled(setRes.automaticRemindersEnabled);
      setDaysBefore(setRes.reminderDaysBefore);
      setDaysAfter(setRes.reminderDaysAfter);
      setMaxReminders(setRes.maxRemindersPerInstallment);
      setMinInterval(setRes.minimumReminderIntervalDays);
      setTimezone(setRes.timezone);
      setDefaultReminderChannel(setRes.defaultReminderChannel ?? "WHATSAPP");

      setWaIntegration(waRes);
      setWaSetup(setupRes);
      setWabaId(waRes?.wabaId ?? "");
      setPhoneNumberId(waRes?.phoneNumberId ?? "");
      setDisplayPhone(waRes?.displayPhoneNumber ?? "");
      await loadDesktopBackups();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [loadDesktopBackups, toast, t.common.unexpectedError]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const switchTab = (next: SettingsTab) => {
    router.replace(`/settings?tab=${next}`);
  };

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSettings(true);
    try {
      const updated = await settingsApi.update({
        automaticRemindersEnabled: autoEnabled,
        reminderDaysBefore: Number(daysBefore),
        reminderDaysAfter: Number(daysAfter),
        maxRemindersPerInstallment: Number(maxReminders),
        minimumReminderIntervalDays: Number(minInterval),
        timezone,
        defaultReminderChannel,
      });
      setSettings(updated);
      toast.success(t.settings.settingsSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingSettings(false);
    }
  };

  const handleConnectWhatsApp = async (embedded: boolean) => {
    setSavingWa(true);
    try {
      const payload = {
        wabaId: wabaId.trim(),
        phoneNumberId: phoneNumberId.trim(),
        displayPhoneNumber: displayPhone.trim() || null,
        accessToken: accessToken.trim(),
        tokenExpiresAt: toIsoInstantFromLocalInput(tokenExpiresAt),
      };
      const res = embedded
        ? await whatsappApi.completeEmbeddedSignup(payload)
        : await whatsappApi.connectOrUpdate(payload);
      setWaIntegration(res);
      setAccessToken("");
      toast.success(t.settings.whatsappUpdatedToast);
      const setup = await whatsappApi.setupInstructions();
      setWaSetup(setup);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingWa(false);
    }
  };

  const handleRotateToken = async (e: React.FormEvent) => {
    e.preventDefault();
    setRotating(true);
    try {
      const res = await whatsappApi.rotateToken({
        accessToken: newToken.trim(),
        tokenExpiresAt: toIsoInstantFromLocalInput(newTokenExp),
      });
      setWaIntegration(res);
      setRotateOpen(false);
      setNewToken("");
      setNewTokenExp("");
      toast.success(t.settings.whatsappTokenRotatedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setRotating(false);
    }
  };

  const handleDisconnect = async () => {
    setDisconnecting(true);
    try {
      const res = await whatsappApi.disconnect();
      setWaIntegration(res);
      setDisconnectOpen(false);
      toast.success(t.settings.whatsappDisconnectedToast);
      const setup = await whatsappApi.setupInstructions();
      setWaSetup(setup);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDisconnecting(false);
    }
  };

  const handleCreateBackup = async (chooseFolder: boolean) => {
    setCreatingBackup(true);
    try {
      let destinationPath: string | null = null;
      if (chooseFolder) {
        const stamp = new Date().toISOString().replace(/[:.]/g, "-").slice(0, 19);
        destinationPath = await pickBackupSavePath(`financial-backup-${stamp}.zip`);
        if (!destinationPath) {
          setCreatingBackup(false);
          return;
        }
      }
      const created = await desktopBackupApi.create(destinationPath);
      toast.success(`${t.desktop.backupCreatedToast} ${created.filePath}`);
      await loadDesktopBackups();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setCreatingBackup(false);
    }
  };

  const handlePickAndInspectBackup = async () => {
    setInspectingBackup(true);
    try {
      const pickedPath = await pickBackupOpenPath();
      if (!pickedPath) {
        setInspectingBackup(false);
        return;
      }
      const inspected = await desktopBackupApi.inspect(pickedPath);
      setRestoreTarget(inspected);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setInspectingBackup(false);
    }
  };

  const handleInspectExistingBackup = async (backup: BackupInfoResponse) => {
    setInspectingBackup(true);
    try {
      const inspected = await desktopBackupApi.inspect(backup.filePath);
      setRestoreTarget(inspected);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setInspectingBackup(false);
    }
  };

  const handleConfirmRestore = async () => {
    if (!restoreTarget) return;
    setRestoringBackup(true);
    try {
      await desktopBackupApi.stageRestore(restoreTarget.filePath);
      const restarted = await applyStagedDesktopRestore();
      if (restarted.status === "ready" && restarted.apiBaseUrl) {
        setDesktopRuntimeConfig(restarted.apiBaseUrl, restarted.apiToken);
      }
      setRestoreTarget(null);
      toast.success(t.desktop.backupRestoredToast);
      logout();
    } catch (err) {
      toast.error(
        err instanceof ApiError
          ? err.message
          : err instanceof Error
            ? err.message
            : t.common.unexpectedError
      );
    } finally {
      setRestoringBackup(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader title={t.settings.title} subtitle={t.settings.subtitle} />

      <div className="mb-6 flex flex-wrap gap-1.5 rounded-xl border border-slate-200 bg-white p-1 w-fit">
        <button
          type="button"
          onClick={() => switchTab("profile")}
          className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
            activeTab === "profile"
              ? "bg-indigo-50 text-indigo-700"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          <Building2 className="h-4 w-4" />
          <span>{t.settings.profileTab}</span>
        </button>
        <button
          type="button"
          onClick={() => switchTab("reminders")}
          className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
            activeTab === "reminders"
              ? "bg-indigo-50 text-indigo-700"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          <Settings className="h-4 w-4" />
          <span>{t.settings.remindersTab}</span>
        </button>
        <button
          type="button"
          onClick={() => switchTab("whatsapp")}
          className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
            activeTab === "whatsapp"
              ? "bg-indigo-50 text-indigo-700"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          <MessageCircle className="h-4 w-4" />
          <span>{t.settings.whatsappTab}</span>
        </button>
        {desktopMode && (
          <button
            type="button"
            onClick={() => switchTab("backup")}
            className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
              activeTab === "backup"
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            <ArchiveRestore className="h-4 w-4" />
            <span>{t.settings.backupTab}</span>
          </button>
        )}
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : activeTab === "profile" && company ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="mb-5 flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-4">
            <div>
              <h2 className="text-lg font-bold text-slate-900">{company.name}</h2>
              <p className="tabular-nums text-sm text-slate-500">
                {formatTaxId(company.taxIdentifier)}
              </p>
            </div>
            <EnumBadge category="companyStatus" value={company.status} />
          </div>

          <dl className="grid grid-cols-1 gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <dt className="text-xs font-semibold uppercase text-slate-400">
                {t.settings.companyEmail}
              </dt>
              <dd className="mt-1 font-medium text-slate-800">{company.email}</dd>
            </div>
            <div>
              <dt className="text-xs font-semibold uppercase text-slate-400">
                {t.settings.phone}
              </dt>
              <dd className="mt-1 font-medium text-slate-800">
                {formatPhone(company.phone)}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-semibold uppercase text-slate-400">
                {t.settings.accountEmail}
              </dt>
              <dd className="mt-1 font-medium text-slate-800">{company.accountEmail}</dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-semibold uppercase text-slate-400">
                {t.customers.address}
              </dt>
              <dd className="mt-1 font-medium text-slate-800">
                {formatAddressLine(company.address)}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-semibold uppercase text-slate-400">
                {t.settings.lastLoginAt}
              </dt>
              <dd className="mt-1 font-medium text-slate-800">
                {formatDateTime(company.lastLoginAt, locale)}
              </dd>
            </div>
          </dl>
        </div>
      ) : activeTab === "reminders" && settings ? (
        <form
          onSubmit={handleSaveSettings}
          className="max-w-2xl space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs"
        >
          <label className="flex cursor-pointer items-start gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
            <input
              type="checkbox"
              checked={autoEnabled}
              onChange={(e) => setAutoEnabled(e.target.checked)}
              className="mt-0.5 h-4 w-4 rounded border-slate-300 text-indigo-600"
            />
            <div>
              <p className="text-sm font-semibold text-slate-900">
                {t.settings.automaticRemindersEnabled}
              </p>
              <p className="text-xs text-slate-500">
                {t.settings.automaticRemindersHelp}
              </p>
            </div>
          </label>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.settings.reminderDaysBefore} required>
              <input
                type="number"
                min={0}
                required
                value={daysBefore}
                onChange={(e) => setDaysBefore(Number(e.target.value))}
                className={`${inputClassName} tabular-nums`}
              />
            </FormField>
            <FormField label={t.settings.reminderDaysAfter} required>
              <input
                type="number"
                min={0}
                required
                value={daysAfter}
                onChange={(e) => setDaysAfter(Number(e.target.value))}
                className={`${inputClassName} tabular-nums`}
              />
            </FormField>
            <FormField label={t.settings.maxRemindersPerInstallment} required>
              <input
                type="number"
                min={1}
                required
                value={maxReminders}
                onChange={(e) => setMaxReminders(Number(e.target.value))}
                className={`${inputClassName} tabular-nums`}
              />
            </FormField>
            <FormField label={t.settings.minimumReminderIntervalDays} required>
              <input
                type="number"
                min={1}
                required
                value={minInterval}
                onChange={(e) => setMinInterval(Number(e.target.value))}
                className={`${inputClassName} tabular-nums`}
              />
            </FormField>
          </div>

          <FormField label={t.settings.timezone} required>
            <select
              value={timezone}
              onChange={(e) => setTimezone(e.target.value)}
              className={inputClassName}
            >
              {TIMEZONES.map((tz) => (
                <option key={tz} value={tz}>
                  {tz}
                </option>
              ))}
            </select>
          </FormField>

          <FormField
            label={t.settings.defaultReminderChannel}
            hint={t.settings.defaultReminderChannelHelp}
            required
          >
            <select
              value={defaultReminderChannel}
              onChange={(e) => setDefaultReminderChannel(e.target.value as NotificationChannel)}
              className={inputClassName}
            >
              {(["WHATSAPP", "EXTERNAL", "EMAIL", "SMS"] as NotificationChannel[]).map((ch) => (
                <option key={ch} value={ch}>
                  {t.enums.notificationChannel[ch]}
                </option>
              ))}
            </select>
          </FormField>

          <div className="flex justify-end">
            <button
              type="submit"
              disabled={savingSettings}
              className="rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {savingSettings ? t.common.saving : t.settings.saveSettings}
            </button>
          </div>
        </form>
      ) : activeTab === "whatsapp" ? (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          {/* Integration Connection Card */}
          <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs xl:col-span-7">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-bold text-slate-900">
                {t.settings.whatsappConnectionTitle}
              </h2>
              {waIntegration && (
                <EnumBadge category="whatsappStatus" value={waIntegration.status} />
              )}
            </div>

            {waIntegration && (
              <div className="grid grid-cols-1 gap-3 rounded-xl bg-slate-50 p-4 text-xs sm:grid-cols-2">
                <div>
                  <span className="font-semibold text-slate-400">
                    {t.settings.tokenStatus}:{" "}
                  </span>
                  <span className="font-semibold text-slate-800">
                    {waIntegration.tokenStatus || (waIntegration.tokenConfigured ? "OK" : "—")}
                  </span>
                </div>
                <div>
                  <span className="font-semibold text-slate-400">
                    {t.settings.verifiedAt}:{" "}
                  </span>
                  <span className="font-semibold text-slate-800">
                    {formatDateTime(waIntegration.verifiedAt, locale)}
                  </span>
                </div>
                {waIntegration.tokenExpiresAt && (
                  <div>
                    <span className="font-semibold text-slate-400">
                      {t.settings.tokenExpiresAt}:{" "}
                    </span>
                    <span className="font-semibold text-slate-800">
                      {formatDateTime(waIntegration.tokenExpiresAt, locale)}
                    </span>
                  </div>
                )}
                {waIntegration.lastError && (
                  <div className="sm:col-span-2 text-rose-700">
                    <strong>{t.settings.lastError}:</strong> {waIntegration.lastError}
                  </div>
                )}
              </div>
            )}

            <div className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField label={t.settings.wabaId} required>
                  <input
                    type="text"
                    maxLength={100}
                    value={wabaId}
                    onChange={(e) => setWabaId(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
                <FormField label={t.settings.phoneNumberId} required>
                  <input
                    type="text"
                    maxLength={100}
                    value={phoneNumberId}
                    onChange={(e) => setPhoneNumberId(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField label={t.settings.displayPhoneNumber} hint={t.common.optional}>
                  <input
                    type="text"
                    maxLength={30}
                    placeholder="+55 11 99999-8888"
                    value={displayPhone}
                    onChange={(e) => setDisplayPhone(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
                <FormField label={t.settings.tokenExpiresAt} hint={t.common.optional}>
                  <input
                    type="datetime-local"
                    value={tokenExpiresAt}
                    onChange={(e) => setTokenExpiresAt(e.target.value)}
                    className={inputClassName}
                  />
                </FormField>
              </div>

              <FormField label={t.settings.accessToken} required>
                <input
                  type="password"
                  maxLength={1000}
                  value={accessToken}
                  onChange={(e) => setAccessToken(e.target.value)}
                  placeholder="EAA..."
                  className={inputClassName}
                />
              </FormField>

              <div className="flex flex-wrap items-center gap-2.5 pt-1">
                <button
                  type="button"
                  disabled={savingWa || !wabaId || !phoneNumberId || !accessToken}
                  onClick={() => void handleConnectWhatsApp(false)}
                  className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  {t.settings.connectOrUpdate}
                </button>
                <button
                  type="button"
                  disabled={savingWa || !wabaId || !phoneNumberId || !accessToken}
                  onClick={() => void handleConnectWhatsApp(true)}
                  className="rounded-xl border border-indigo-200 bg-indigo-50 px-4 py-2 text-sm font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
                >
                  {t.settings.embeddedSignup}
                </button>
                {waIntegration && (
                  <button
                    type="button"
                    onClick={() => setRotateOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <KeyRound className="h-4 w-4" />
                    <span>{t.settings.rotateToken}</span>
                  </button>
                )}
                {waIntegration?.status === "CONNECTED" && (
                  <button
                    type="button"
                    onClick={() => setDisconnectOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100"
                  >
                    <Unplug className="h-4 w-4" />
                    <span>{t.settings.disconnect}</span>
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* Setup Guide */}
          <div
            id="setup"
            className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs xl:col-span-5"
          >
            <h2 className="text-base font-bold text-slate-900">
              {t.settings.setupGuideTitle}
            </h2>
            {waSetup && (
              <div className="space-y-4 text-xs">
                <div className="space-y-1.5 rounded-xl bg-slate-50 p-3.5">
                  <p className="font-semibold text-slate-500">
                    {t.settings.webhookCallback}
                  </p>
                  <code className="block break-all rounded bg-white px-2.5 py-1.5 font-mono text-slate-800 ring-1 ring-slate-200">
                    {waSetup.webhookCallbackPath}
                  </code>
                  <p className="pt-1 text-slate-500">
                    {t.settings.apiVersion}: <strong>{waSetup.apiVersion}</strong>
                  </p>
                </div>

                {waSetup.requiredPermissions.length > 0 && (
                  <div>
                    <p className="mb-1.5 font-semibold text-slate-600">
                      {t.settings.requiredPermissions}
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {waSetup.requiredPermissions.map((perm) => (
                        <span
                          key={perm}
                          className="rounded-md bg-indigo-50 px-2 py-0.5 font-mono text-[11px] font-medium text-indigo-700"
                        >
                          {perm}
                        </span>
                      ))}
                    </div>
                  </div>
                )}

                {waSetup.steps.length > 0 && (
                  <ol className="list-decimal space-y-1.5 pl-4 text-slate-600">
                    {waSetup.steps.map((step, i) => (
                      <li key={i} className="leading-relaxed">
                        {step}
                      </li>
                    ))}
                  </ol>
                )}
              </div>
            )}
          </div>
        </div>
      ) : activeTab === "backup" && desktopMode ? (
        <div className="space-y-6">
          <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-100 pb-5">
              <div>
                <h2 className="text-lg font-bold text-slate-900">{t.desktop.backupTitle}</h2>
                <p className="mt-1 text-sm text-slate-600">{t.desktop.backupSubtitle}</p>
              </div>
              <div className="flex flex-wrap items-center gap-2.5">
                <button
                  type="button"
                  disabled={creatingBackup}
                  onClick={() => void handleCreateBackup(true)}
                  className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
                >
                  <HardDriveDownload className="h-4 w-4" />
                  <span>{creatingBackup ? t.desktop.backupCreating : t.desktop.backupChooseFolder}</span>
                </button>
                <button
                  type="button"
                  disabled={creatingBackup}
                  onClick={() => void handleCreateBackup(false)}
                  className="inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
                >
                  <span>{t.desktop.backupQuickLocal}</span>
                </button>
                <button
                  type="button"
                  disabled={inspectingBackup}
                  onClick={() => void handlePickAndInspectBackup()}
                  className="inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
                >
                  <FolderOpen className="h-4 w-4" />
                  <span>
                    {inspectingBackup ? t.desktop.backupInspecting : t.desktop.backupRestoreFromFile}
                  </span>
                </button>
              </div>
            </div>

            <div className="mt-5">
              <h3 className="mb-3 text-sm font-bold text-slate-800">{t.desktop.backupRecentTitle}</h3>
              {backups.length === 0 ? (
                <p className="rounded-xl border border-dashed border-slate-200 py-8 text-center text-sm text-slate-500">
                  {t.desktop.backupEmpty}
                </p>
              ) : (
                <div className="divide-y divide-slate-100 rounded-xl border border-slate-200">
                  {backups.map((b) => (
                    <div
                      key={b.filePath}
                      className="flex flex-wrap items-center justify-between gap-3 px-4 py-3 text-sm"
                    >
                      <div className="min-w-0 space-y-0.5">
                        <p className="truncate font-semibold text-slate-900">{b.fileName}</p>
                        <p className="text-xs text-slate-500">
                          {formatDateTime(b.createdAt, locale)} · {formatFileSize(b.fileSizeBytes)} ·{" "}
                          {t.desktop.backupVersionLabel} {b.appVersion} · {t.desktop.backupSchemaLabel} v
                          {b.schemaVersion}
                        </p>
                      </div>
                      <button
                        type="button"
                        disabled={inspectingBackup}
                        onClick={() => void handleInspectExistingBackup(b)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <ArchiveRestore className="h-3.5 w-3.5" />
                        <span>{t.desktop.backupRestoreAction}</span>
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
                <ShieldCheck className="h-5 w-5" />
              </div>
              <div className="min-w-0 space-y-1.5 text-sm">
                <h3 className="font-bold text-slate-900">{t.desktop.dataFolderTitle}</h3>
                <p className="text-slate-600">{t.desktop.dataFolderDescription}</p>
                {desktopEnv?.dataDir && (
                  <p className="font-mono text-xs text-slate-700">
                    <span className="font-sans font-semibold text-slate-500">
                      {t.desktop.dataFolderPathLabel}:{" "}
                    </span>
                    {desktopEnv.dataDir}
                  </p>
                )}
              </div>
            </div>
          </div>
        </div>
      ) : null}

      {/* Rotate Token Modal */}
      <Modal
        open={rotateOpen}
        onClose={() => setRotateOpen(false)}
        title={t.settings.rotateToken}
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setRotateOpen(false)}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="rotate-token-form"
              disabled={rotating}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {rotating ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="rotate-token-form" onSubmit={handleRotateToken} className="space-y-4">
          <FormField label={t.settings.accessToken} required>
            <input
              type="password"
              required
              value={newToken}
              onChange={(e) => setNewToken(e.target.value)}
              className={inputClassName}
            />
          </FormField>
          <FormField label={t.settings.tokenExpiresAt} hint={t.common.optional}>
            <input
              type="datetime-local"
              value={newTokenExp}
              onChange={(e) => setNewTokenExp(e.target.value)}
              className={inputClassName}
            />
          </FormField>
        </form>
      </Modal>

      <ConfirmDialog
        open={disconnectOpen}
        onClose={() => setDisconnectOpen(false)}
        onConfirm={handleDisconnect}
        title={t.settings.disconnectTitle}
        message={t.settings.disconnectMessage}
        confirmLabel={t.settings.disconnect}
        loading={disconnecting}
      />

      <Modal
        open={Boolean(restoreTarget)}
        onClose={() => !restoringBackup && setRestoreTarget(null)}
        title={t.desktop.backupRestoreModalTitle}
        size="md"
        footer={
          <>
            <button
              type="button"
              disabled={restoringBackup}
              onClick={() => setRestoreTarget(null)}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700"
            >
              {t.common.cancel}
            </button>
            <button
              type="button"
              disabled={restoringBackup || !restoreTarget?.compatible}
              onClick={() => void handleConfirmRestore()}
              className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
            >
              {restoringBackup ? t.desktop.backupRestoring : t.desktop.backupConfirmRestore}
            </button>
          </>
        }
      >
        {restoreTarget && (
          <div className="space-y-4 text-sm">
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs font-medium text-amber-900">
              {t.desktop.backupRestoreWarning}
            </div>
            <div className="space-y-2 rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-xs">
              <p className="font-semibold text-slate-900">{restoreTarget.fileName}</p>
              <p className="text-slate-600">
                {formatDateTime(restoreTarget.createdAt, locale)} · {t.desktop.backupVersionLabel}{" "}
                {restoreTarget.appVersion} · {t.desktop.backupSchemaLabel} v{restoreTarget.schemaVersion}
              </p>
              <p className="text-slate-600">
                {t.desktop.backupRecordsLabel}:{" "}
                {Object.entries(restoreTarget.tableCounts || {})
                  .map(([k, v]) => `${k}: ${v}`)
                  .join(" · ")}
              </p>
              <p
                className={`font-semibold ${
                  restoreTarget.compatible ? "text-emerald-700" : "text-rose-700"
                }`}
              >
                {restoreTarget.compatible
                  ? t.desktop.backupSafetyNote
                  : restoreTarget.compatibilityNote || t.desktop.backupIncompatibleNote}
              </p>
            </div>
          </div>
        )}
      </Modal>
    </AppShell>
  );
}

export default function SettingsPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <SettingsContent />
    </Suspense>
  );
}
