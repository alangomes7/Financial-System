"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ArchiveRestore,
  Building2,
  Download,
  FileText,
  FolderOpen,
  HardDriveDownload,
  KeyRound,
  Lock,
  Monitor,
  ShieldCheck,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { CompanyProfilePanel } from "@/components/company/CompanyProfilePanel";
import { OwnCredentialsFormFields } from "@/components/auth/UpdateOwnCredentialsModal";
import { PageHeader } from "@/components/ui/PageHeader";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { companyApi, desktopBackupApi, settingsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { useAuth } from "@/lib/auth-context";
import { saveDownloadedFile } from "@/lib/file-saver";
import {
  applyStagedDesktopRestore,
  getDesktopAutostartEnabled,
  getDesktopEnvironmentInfo,
  isDesktopMode,
  pickBackupOpenPath,
  pickBackupSavePath,
  setDesktopAutostartEnabled,
  setDesktopRuntimeConfig,
  type DesktopEnvironmentInfo,
} from "@/lib/desktop-runtime";
import { formatDateTime, formatFileSize } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  BackupInfoResponse,
  BackupScheduleConfig,
  CompanyResponse,
  CompanySettingsResponse,
} from "@/types/api";

type SettingsTab = "profile" | "credentials" | "branding" | "backup";

function SettingsContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();
  const { session, setCompanyProfile, logout } = useAuth();
  const desktopMode = isDesktopMode();
  const isSystemAdmin = session?.accountType === "SYSTEM_ADMIN";

  const tabParam = searchParams.get("tab") as SettingsTab | null;
  const legacyCredentialsParam = searchParams.get("credentials") === "1";

  const activeTab: SettingsTab = isSystemAdmin
    ? "credentials"
    : legacyCredentialsParam || tabParam === "credentials"
      ? "credentials"
      : tabParam === "branding" || (tabParam === "backup" && desktopMode)
        ? tabParam
        : "profile";

  const [company, setCompany] = useState<CompanyResponse | null>(null);
  const [settings, setSettings] = useState<CompanySettingsResponse | null>(null);
  const shouldFetch = !isSystemAdmin;
  const requestKey = `${desktopMode}:${isSystemAdmin}`;
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const loading = shouldFetch && loadedKey !== requestKey;

  useEffect(() => {
    if (legacyCredentialsParam) {
      router.replace("/settings?tab=credentials");
    }
  }, [legacyCredentialsParam, router]);

  // Desktop Backup & Restore
  const [desktopEnv, setDesktopEnv] = useState<DesktopEnvironmentInfo | null>(null);
  const [backups, setBackups] = useState<BackupInfoResponse[]>([]);
  const [creatingBackup, setCreatingBackup] = useState(false);
  const [backupEncryptionPassword, setBackupEncryptionPassword] = useState("");
  const [inspectingBackup, setInspectingBackup] = useState(false);
  const [restoreTarget, setRestoreTarget] = useState<BackupInfoResponse | null>(null);
  const [restoreUserPassword, setRestoreUserPassword] = useState("");
  const [restoreDecryptionPassword, setRestoreDecryptionPassword] = useState("");
  const [restoringBackup, setRestoringBackup] = useState(false);
  const [schedule, setSchedule] = useState<BackupScheduleConfig>({
    enabled: false,
    frequency: "DAILY",
    destinationDir: "",
    retentionCount: 7,
  });
  const [savingSchedule, setSavingSchedule] = useState(false);
  const [autostartEnabled, setAutostartEnabled] = useState(false);
  const [togglingAutostart, setTogglingAutostart] = useState(false);

  const loadDesktopBackups = useCallback(async () => {
    if (!desktopMode || isSystemAdmin) return;
    try {
      const [listRes, envRes, schedRes, autostartRes] = await Promise.all([
        desktopBackupApi.list(),
        getDesktopEnvironmentInfo().catch(() => null),
        desktopBackupApi.getSchedule().catch(() => null),
        getDesktopAutostartEnabled().catch(() => false),
      ]);
      setBackups(listRes);
      if (envRes) setDesktopEnv(envRes);
      if (schedRes) setSchedule(schedRes);
      setAutostartEnabled(Boolean(autostartRes));
    } catch {
      // ignore background backup list errors
    }
  }, [desktopMode, isSystemAdmin]);

  const handleToggleAutostart = async (nextEnabled: boolean) => {
    setTogglingAutostart(true);
    try {
      const confirmed = await setDesktopAutostartEnabled(nextEnabled);
      setAutostartEnabled(confirmed);
      toast.success(
        confirmed
          ? t.desktop.autostartSavedEnabledToast
          : t.desktop.autostartSavedDisabledToast
      );
    } catch (err) {
      toast.error(
        err instanceof Error ? err.message : t.common.unexpectedError
      );
    } finally {
      setTogglingAutostart(false);
    }
  };

  useEffect(() => {
    if (!shouldFetch) return;
    let active = true;
    async function load() {
      try {
        const [compRes, setRes] = await Promise.all([companyApi.me(), settingsApi.get()]);
        if (!active) return;
        setCompany(compRes);
        setSettings(setRes);
        await loadDesktopBackups();
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoadedKey(requestKey);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [loadDesktopBackups, requestKey, shouldFetch, toast, t.common.unexpectedError]);

  const switchTab = (next: SettingsTab) => {
    router.replace(`/settings?tab=${next}`);
  };

  const handleCreateBackup = async (chooseFolder: boolean) => {
    setCreatingBackup(true);
    try {
      let destinationPath: string | null = null;
      if (chooseFolder) {
        const stamp = new Date().toISOString().replace(/[:.]/g, "-").slice(0, 19);
        destinationPath = await pickBackupSavePath(`financial-system-backup-${stamp}.zip`);
        if (!destinationPath) {
          setCreatingBackup(false);
          return;
        }
      }
      const created = await desktopBackupApi.create(
        destinationPath,
        backupEncryptionPassword.trim() || null
      );
      setBackupEncryptionPassword("");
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

  const handleDownloadBackup = async (backup: BackupInfoResponse) => {
    try {
      const result = await saveDownloadedFile({
        title: t.desktop.backupDownload,
        defaultFileName: backup.fileName,
        mimeType: "application/zip",
        fetchFile: () => desktopBackupApi.download(backup.fileName),
      });
      if (result.status === "saved") {
        toast.success(t.common.fileSavedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    }
  };

  const handleSaveSchedule = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSchedule(true);
    try {
      const saved = await desktopBackupApi.updateSchedule({
        ...schedule,
        destinationDir: schedule.destinationDir?.trim() || null,
        retentionCount: Math.max(1, Number(schedule.retentionCount) || 7),
      });
      setSchedule(saved);
      toast.success(t.desktop.backupScheduleSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingSchedule(false);
    }
  };

  const handleInspectExistingBackup = async (backup: BackupInfoResponse) => {
    if (backup.encrypted) {
      setRestoreUserPassword("");
      setRestoreDecryptionPassword("");
      setRestoreTarget(backup);
      return;
    }
    setInspectingBackup(true);
    try {
      const inspected = await desktopBackupApi.inspect(backup.filePath);
      setRestoreUserPassword("");
      setRestoreDecryptionPassword("");
      setRestoreTarget(inspected);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setInspectingBackup(false);
    }
  };

  const handleConfirmRestore = async () => {
    if (!restoreTarget || !restoreUserPassword.trim()) return;
    setRestoringBackup(true);
    try {
      await desktopBackupApi.stageRestore(
        restoreTarget.filePath,
        restoreUserPassword,
        restoreTarget.encrypted ? restoreDecryptionPassword : null
      );
      const restarted = await applyStagedDesktopRestore();
      if (restarted.status === "ready" && restarted.apiBaseUrl) {
        setDesktopRuntimeConfig(restarted.apiBaseUrl, restarted.apiToken);
      }
      setRestoreTarget(null);
      setRestoreUserPassword("");
      setRestoreDecryptionPassword("");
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

  const currentCredentialsEmail =
    (!isSystemAdmin ? company?.accountEmail || session?.email : session?.email) || "";

  return (
    <AppShell>
      <PageHeader
        title={t.settings.title}
        subtitle={
          isSystemAdmin
            ? t.auth.updateOwnCredentialsSubtitle
            : t.settings.subtitle
        }
      />

      <div className="mb-6 flex flex-wrap gap-1.5 rounded-xl border border-slate-200 bg-white p-1 w-fit">
        {!isSystemAdmin && (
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
        )}
        <button
          type="button"
          onClick={() => switchTab("credentials")}
          className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
            activeTab === "credentials"
              ? "bg-indigo-50 text-indigo-700"
              : "text-slate-600 hover:text-slate-900"
          }`}
        >
          <KeyRound className="h-4 w-4" />
          <span>{t.settings.credentialsTab}</span>
        </button>
        {!isSystemAdmin && (
          <button
            type="button"
            onClick={() => switchTab("branding")}
            className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
              activeTab === "branding"
                ? "bg-indigo-50 text-indigo-700"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            <FileText className="h-4 w-4" />
            <span>{t.settings.brandingTab}</span>
          </button>
        )}
        {!isSystemAdmin && desktopMode && (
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
      ) : activeTab === "credentials" ? (
        <div className="max-w-3xl rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="mb-5 flex items-start gap-3 border-b border-slate-100 pb-5">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-700">
              <KeyRound className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-slate-900">
                {t.auth.updateOwnCredentialsTitle}
              </h2>
              <p className="mt-0.5 text-sm text-slate-500">
                {t.auth.updateOwnCredentialsSubtitle}
              </p>
            </div>
          </div>
          <OwnCredentialsFormFields
            key={currentCredentialsEmail}
            initialEmail={currentCredentialsEmail}
            inlineActions
            onSaved={(nextEmail) => {
              if (company) {
                const updatedCompany = { ...company, accountEmail: nextEmail };
                setCompany(updatedCompany);
                setCompanyProfile(updatedCompany);
              }
            }}
          />
        </div>
      ) : activeTab === "profile" && company ? (
        <CompanyProfilePanel
          mode="profile"
          company={company}
          settings={settings}
          onCompanyUpdated={setCompany}
          onSettingsUpdated={setSettings}
        />
      ) : activeTab === "branding" && settings ? (
        <CompanyProfilePanel
          mode="branding"
          company={company}
          settings={settings}
          onCompanyUpdated={setCompany}
          onSettingsUpdated={setSettings}
        />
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

            <div className="mt-4 max-w-md">
              <FormField label={t.desktop.backupEncryptionLabel} hint={t.common.optional}>
                <input
                  type="password"
                  autoComplete="new-password"
                  placeholder={t.desktop.backupEncryptionPlaceholder}
                  value={backupEncryptionPassword}
                  onChange={(e) => setBackupEncryptionPassword(e.target.value)}
                  className={inputClassName}
                />
              </FormField>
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
                        <p className="flex items-center gap-2 truncate font-semibold text-slate-900">
                          <span className="truncate">{b.fileName}</span>
                          {b.encrypted && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">
                              <Lock className="h-3 w-3" />
                              {t.desktop.backupEncryptedBadge}
                            </span>
                          )}
                        </p>
                        <p className="text-xs text-slate-500">
                          {formatDateTime(b.createdAt, locale)} · {formatFileSize(b.fileSizeBytes)} ·{" "}
                          {t.desktop.backupVersionLabel} {b.appVersion} · {t.desktop.backupSchemaLabel} v
                          {b.schemaVersion}
                        </p>
                      </div>
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => void handleDownloadBackup(b)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                        >
                          <Download className="h-3.5 w-3.5" />
                          <span>{t.desktop.backupDownload}</span>
                        </button>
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
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          <form
            onSubmit={handleSaveSchedule}
            className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs space-y-4"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-base font-bold text-slate-900">{t.desktop.backupScheduleTitle}</h3>
              <label className="inline-flex cursor-pointer items-center gap-2 text-sm font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={schedule.enabled}
                  onChange={(e) => setSchedule((prev) => ({ ...prev, enabled: e.target.checked }))}
                  className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                <span>{t.desktop.backupScheduleEnabled}</span>
              </label>
            </div>
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
              <FormField label={t.desktop.backupScheduleFrequency}>
                <select
                  value={schedule.frequency}
                  onChange={(e) =>
                    setSchedule((prev) => ({
                      ...prev,
                      frequency: e.target.value as BackupScheduleConfig["frequency"],
                    }))
                  }
                  className={inputClassName}
                >
                  <option value="DAILY">{t.desktop.backupScheduleDaily}</option>
                  <option value="WEEKLY">{t.desktop.backupScheduleWeekly}</option>
                  <option value="MONTHLY">{t.desktop.backupScheduleMonthly}</option>
                </select>
              </FormField>
              <FormField label={t.desktop.backupScheduleRetention}>
                <input
                  type="number"
                  min={1}
                  max={365}
                  value={schedule.retentionCount}
                  onChange={(e) =>
                    setSchedule((prev) => ({
                      ...prev,
                      retentionCount: Math.max(1, Number(e.target.value) || 1),
                    }))
                  }
                  className={inputClassName}
                />
              </FormField>
              <FormField label={t.desktop.backupScheduleDestination} hint={t.common.optional}>
                <input
                  type="text"
                  value={schedule.destinationDir || ""}
                  onChange={(e) =>
                    setSchedule((prev) => ({ ...prev, destinationDir: e.target.value }))
                  }
                  className={inputClassName}
                />
              </FormField>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
              <p className="text-xs text-slate-500">
                {schedule.lastAutoBackupAt
                  ? `${t.desktop.backupScheduleLastRun}: ${formatDateTime(schedule.lastAutoBackupAt, locale)} (${schedule.lastStatus || "OK"})`
                  : ""}
              </p>
              <button
                type="submit"
                disabled={savingSchedule}
                className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
              >
                {savingSchedule ? t.common.saving : t.common.save}
              </button>
            </div>
          </form>

          <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div className="flex items-start gap-3">
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-700">
                  <Monitor className="h-5 w-5" />
                </div>
                <div className="min-w-0 space-y-1 text-sm">
                  <h3 className="font-bold text-slate-900">{t.desktop.startupTitle}</h3>
                  <p className="text-slate-600">{t.desktop.startupDescription}</p>
                </div>
              </div>
              <label className="inline-flex cursor-pointer items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm font-medium text-slate-800">
                <input
                  type="checkbox"
                  disabled={togglingAutostart}
                  checked={autostartEnabled}
                  onChange={(e) => void handleToggleAutostart(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500 disabled:opacity-50"
                />
                <span>{t.desktop.autostartToggleLabel}</span>
              </label>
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
              disabled={
                restoringBackup ||
                !restoreTarget?.compatible ||
                !restoreUserPassword.trim() ||
                Boolean(restoreTarget?.encrypted && !restoreDecryptionPassword.trim())
              }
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
            {restoreTarget.encrypted && (
              <FormField label={t.desktop.backupRestoreDecryptionPasswordLabel} required>
                <input
                  type="password"
                  required
                  autoComplete="off"
                  value={restoreDecryptionPassword}
                  onChange={(e) => setRestoreDecryptionPassword(e.target.value)}
                  className={inputClassName}
                />
              </FormField>
            )}
            <FormField label={t.desktop.backupRestoreUserPasswordLabel} required>
              <input
                type="password"
                required
                autoComplete="current-password"
                value={restoreUserPassword}
                onChange={(e) => setRestoreUserPassword(e.target.value)}
                className={inputClassName}
              />
            </FormField>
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
