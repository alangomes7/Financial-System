"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  BellRing,
  CheckCircle2,
  Copy,
  Download,
  Edit2,
  ExternalLink,
  Eye,
  FileText,
  Plus,
  Send,
  Sparkles,
  XCircle,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { FileUploadDropzone } from "@/components/ui/FileUploadDropzone";
import { customersApi, installmentsApi, remindersApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { saveBlobFile, saveDownloadedFile } from "@/lib/file-saver";
import {
  formatCurrency,
  formatDate,
  formatDateTime,
  formatFileSize,
  toIsoInstantFromLocalInput,
  toLocalDateTimeInputValue,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  InstallmentResponse,
  NotificationChannel,
  NotificationStatus,
  ReminderAttachmentResponse,
  ReminderDeliveryResponse,
  ReminderResponse,
  ReminderTriggerType,
} from "@/types/api";

const STATUS_OPTIONS: Array<NotificationStatus | ""> = [
  "",
  "PENDING",
  "PROCESSING",
  "SENT",
  "DELIVERED",
  "READ",
  "FAILED",
  "CANCELLED",
];
const CHANNELS: NotificationChannel[] = ["WHATSAPP", "EXTERNAL", "EMAIL", "SMS"];
const PAGE_SIZE = 10;

function buildExternalWhatsAppUrl(
  phone: string | null | undefined,
  text: string
): string | null {
  if (!phone) return null;
  const digits = phone.replace(/\D/g, "");
  if (digits.length < 10) return null;
  const normalized = digits.length <= 11 ? `55${digits}` : digits;
  return `https://wa.me/${normalized}?text=${encodeURIComponent(text)}`;
}

function RemindersContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const statusParam = (searchParams.get("status") as NotificationStatus | null) || "";
  const triggerParam = (searchParams.get("triggerType") as ReminderTriggerType | null) || "";
  const modeParam = (searchParams.get("mode") as "whatsapp" | "external" | null) || "";
  const customerFilterParam = searchParams.get("customerId") || "";
  const actionParam = searchParams.get("action");
  const prefillInstallmentId = searchParams.get("installmentId") || "";

  const [reminders, setReminders] = useState<ReminderResponse[]>([]);
  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [installments, setInstallments] = useState<InstallmentResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [generating, setGenerating] = useState(false);
  const [page, setPage] = useState(1);

  // Create / Edit modal
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ReminderResponse | null>(null);
  const [customerId, setCustomerId] = useState("");
  const [installmentId, setInstallmentId] = useState("");
  const [channel, setChannel] = useState<NotificationChannel>("WHATSAPP");
  const [message, setMessage] = useState("");
  const [scheduledAt, setScheduledAt] = useState("");
  const [sendImmediately, setSendImmediately] = useState(false);
  const [existingAttachments, setExistingAttachments] = useState<ReminderAttachmentResponse[]>(
    []
  );
  const [removedAttachmentIds, setRemovedAttachmentIds] = useState<string[]>([]);
  const [pendingFiles, setPendingFiles] = useState<File[]>([]);
  const [uploadProgress, setUploadProgress] = useState<number | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  // Detail modal
  const [detailTarget, setDetailTarget] = useState<ReminderResponse | null>(null);
  const [deliveries, setDeliveries] = useState<ReminderDeliveryResponse[]>([]);
  const [loadingDeliveries, setLoadingDeliveries] = useState(false);
  const [attachmentActionId, setAttachmentActionId] = useState<string | null>(null);
  const [previewAttachment, setPreviewAttachment] = useState<{
    fileName: string;
    contentType: string;
    url: string;
    blob: Blob;
  } | null>(null);

  // Mark-sent & cancel modals
  const [markSentTarget, setMarkSentTarget] = useState<ReminderResponse | null>(null);
  const [markSentNotes, setMarkSentNotes] = useState("");
  const [cancelTarget, setCancelTarget] = useState<ReminderResponse | null>(null);
  const [acting, setActing] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [remRes, custRes, instRes] = await Promise.all([
        remindersApi.list({
          status: statusParam || undefined,
          triggerType: triggerParam || undefined,
          externalOnly:
            modeParam === "external" ? true : modeParam === "whatsapp" ? false : undefined,
          customerId: actionParam !== "new" && customerFilterParam ? customerFilterParam : undefined,
        }),
        customersApi.list(),
        installmentsApi.list(),
      ]);
      setReminders(remRes);
      setCustomers(custRes);
      setInstallments(instRes);
      setPage(1);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLoading(false);
    }
  }, [
    actionParam,
    customerFilterParam,
    modeParam,
    statusParam,
    toast,
    triggerParam,
    t.common.unexpectedError,
  ]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const customerMap = useMemo(() => {
    const map = new Map<string, CustomerResponse>();
    for (const c of customers) map.set(c.id, c);
    return map;
  }, [customers]);

  const installmentMap = useMemo(() => {
    const map = new Map<string, InstallmentResponse>();
    for (const i of installments) map.set(i.id, i);
    return map;
  }, [installments]);

  const openCreateModal = useCallback(
    (prefillCust?: string, prefillInst?: string) => {
      setEditing(null);
      setCustomerId(prefillCust || customers[0]?.id || "");
      setInstallmentId(prefillInst || "");
      setChannel("WHATSAPP");
      setMessage("");
      setScheduledAt("");
      setSendImmediately(false);
      setExistingAttachments([]);
      setRemovedAttachmentIds([]);
      setPendingFiles([]);
      setUploadProgress(null);
      setFieldErrors({});
      setModalOpen(true);
    },
    [customers]
  );

  useEffect(() => {
    if (actionParam === "new" && customers.length > 0) {
      openCreateModal(customerFilterParam || undefined, prefillInstallmentId || undefined);
    }
  }, [actionParam, customerFilterParam, customers.length, openCreateModal, prefillInstallmentId]);

  const openEditModal = (r: ReminderResponse) => {
    setEditing(r);
    setCustomerId(r.customerId);
    setInstallmentId(r.installmentId || "");
    setChannel(r.channel);
    setMessage(r.message);
    setScheduledAt(toLocalDateTimeInputValue(r.scheduledAt));
    setSendImmediately(false);
    setExistingAttachments(r.attachments || []);
    setRemovedAttachmentIds([]);
    setPendingFiles([]);
    setUploadProgress(null);
    setFieldErrors({});
    setModalOpen(true);
  };

  const closeModal = () => {
    setModalOpen(false);
    setPendingFiles([]);
    setRemovedAttachmentIds([]);
    setUploadProgress(null);
    if (actionParam === "new") {
      router.replace("/reminders");
    }
  };

  const applyTemplate = () => {
    const cust = customerMap.get(customerId);
    const inst = installmentId ? installmentMap.get(installmentId) : undefined;
    const custName = cust?.name || (locale === "pt-BR" ? "Cliente" : "Customer");

    if (locale === "pt-BR") {
      if (inst) {
        setMessage(
          `Olá ${custName}, lembramos que a parcela #${inst.installmentNumber} no valor de ${formatCurrency(inst.outstandingBalance)} vence em ${formatDate(inst.dueDate, locale)}. Conte conosco se precisar de ajuda!`
        );
      } else {
        setMessage(
          `Olá ${custName}, estamos entrando em contato referente ao seu pagamento em aberto. Caso já tenha efetuado o pagamento, desconsidere esta mensagem.`
        );
      }
    } else if (inst) {
      setMessage(
        `Hello ${custName}, this is a friendly reminder that installment #${inst.installmentNumber} (${formatCurrency(inst.outstandingBalance)}) is due on ${formatDate(inst.dueDate, locale)}. Please let us know if you need any assistance.`
      );
    } else {
      setMessage(
        `Hello ${custName}, we are reaching out regarding your open payment balance. Please disregard this message if payment has already been completed.`
      );
    }
  };

  const handleAddFiles = (files: File[]) => {
    setPendingFiles((prev) => [...prev, ...files]);
  };

  const handleRemovePendingFile = (idx: number) => {
    setPendingFiles((prev) => prev.filter((_, i) => i !== idx));
  };

  const handleReplacePendingFile = (idx: number, file: File) => {
    setPendingFiles((prev) => prev.map((existing, i) => (i === idx ? file : existing)));
  };

  const handleRemoveExistingAttachment = (attachmentId: string) => {
    setExistingAttachments((prev) => prev.filter((a) => a.id !== attachmentId));
    setRemovedAttachmentIds((prev) => [...prev, attachmentId]);
  };

  const handleViewAttachment = async (
    reminderId: string,
    att: ReminderAttachmentResponse
  ) => {
    setAttachmentActionId(att.id);
    try {
      const { blob, contentType } = await remindersApi.fetchAttachmentBlob(
        reminderId,
        att.id,
        false
      );
      const url = URL.createObjectURL(blob);
      setPreviewAttachment((prev) => {
        if (prev?.url) URL.revokeObjectURL(prev.url);
        return {
          fileName: att.fileName,
          contentType: contentType || att.fileType,
          url,
          blob,
        };
      });
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setAttachmentActionId(null);
    }
  };

  const handleDownloadAttachment = async (
    reminderId: string,
    att: ReminderAttachmentResponse
  ) => {
    setAttachmentActionId(att.id);
    try {
      const result = await saveDownloadedFile({
        title: t.reminders.downloadAttachment,
        defaultFileName: att.fileName,
        mimeType: att.fileType,
        fetchFile: () => remindersApi.fetchAttachmentBlob(reminderId, att.id, true),
      });
      if (result.status === "saved") {
        toast.success(t.reminders.attachmentSavedToast);
      }
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setAttachmentActionId(null);
    }
  };

  const closePreviewModal = () => {
    setPreviewAttachment((prev) => {
      if (prev?.url) URL.revokeObjectURL(prev.url);
      return null;
    });
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setFieldErrors({});

    try {
      if (editing) {
        await remindersApi.update(editing.id, {
          message: message.trim(),
          scheduledAt: toIsoInstantFromLocalInput(scheduledAt),
          channel,
        });
        for (const attachmentId of removedAttachmentIds) {
          await remindersApi.deleteAttachment(editing.id, attachmentId);
        }
        if (pendingFiles.length > 0) {
          setUploadProgress(0);
          await remindersApi.uploadAttachments(editing.id, pendingFiles, setUploadProgress);
        }
        toast.success(t.reminders.updatedToast);
      } else {
        const payload = {
          customerId,
          installmentId: installmentId || null,
          channel,
          message: message.trim(),
          scheduledAt: toIsoInstantFromLocalInput(scheduledAt),
          sendImmediately,
        };
        if (pendingFiles.length > 0) {
          setUploadProgress(0);
          await remindersApi.createWithFiles(payload, pendingFiles, setUploadProgress);
        } else {
          await remindersApi.create(payload);
        }
        toast.success(
          channel === "WHATSAPP" || !sendImmediately
            ? t.reminders.createdToast
            : t.reminders.markedSentToast
        );
      }
      closeModal();
      await loadData();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
      setUploadProgress(null);
    }
  };

  const openDetails = async (r: ReminderResponse) => {
    setDetailTarget(r);
    setLoadingDeliveries(true);
    try {
      const del = await remindersApi.deliveries(r.id);
      setDeliveries(del);
    } catch {
      setDeliveries(r.deliveries || []);
    } finally {
      setLoadingDeliveries(false);
    }
  };

  const handleSendNow = async (r: ReminderResponse) => {
    setActing(true);
    try {
      const updated = await remindersApi.sendNow(r.id);
      toast.success(t.reminders.sentToast);
      if (detailTarget?.id === r.id) {
        setDetailTarget(updated);
        setDeliveries(updated.deliveries || []);
      }
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActing(false);
    }
  };

  const handleMarkSent = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!markSentTarget) return;
    setActing(true);
    try {
      const updated = await remindersApi.markSent(markSentTarget.id, {
        notes: markSentNotes.trim() || null,
      });
      toast.success(t.reminders.markedSentToast);
      if (detailTarget?.id === markSentTarget.id) {
        setDetailTarget(updated);
        setDeliveries(updated.deliveries || []);
      }
      setMarkSentTarget(null);
      setMarkSentNotes("");
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActing(false);
    }
  };

  const handleCopyMessage = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      toast.success(t.reminders.messageCopiedToast);
    } catch {
      toast.error(t.common.unexpectedError);
    }
  };

  const handleCancelReminder = async () => {
    if (!cancelTarget) return;
    setActing(true);
    try {
      await remindersApi.cancel(cancelTarget.id);
      toast.success(t.reminders.cancelledToast);
      setCancelTarget(null);
      setDetailTarget(null);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setActing(false);
    }
  };

  const handleGenerateAutomatic = async () => {
    setGenerating(true);
    try {
      const res = await remindersApi.generateAutomatic();
      toast.success(`${t.reminders.generatedToast}: ${res.generatedCount}`);
      await loadData();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setGenerating(false);
    }
  };

  const updateFilters = (
    nextStatus: string,
    nextTrigger: string,
    nextMode: string = modeParam
  ) => {
    const qs = new URLSearchParams();
    if (nextStatus) qs.set("status", nextStatus);
    if (nextTrigger) qs.set("triggerType", nextTrigger);
    if (nextMode) qs.set("mode", nextMode);
    const str = qs.toString();
    router.replace(str ? `/reminders?${str}` : "/reminders");
  };

  const totalPages = Math.max(1, Math.ceil(reminders.length / PAGE_SIZE));
  const pagedReminders = reminders.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE);

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.reminders.title}
        subtitle={t.reminders.subtitle}
        actions={
          <>
            <button
              type="button"
              onClick={() => void handleGenerateAutomatic()}
              disabled={generating}
              className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-3.5 py-2 text-sm font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
            >
              <Sparkles className="h-4 w-4" />
              <span>{t.reminders.generateAutomatic}</span>
            </button>
            <button
              type="button"
              onClick={() => openCreateModal()}
              disabled={customers.length === 0}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:opacity-50"
            >
              <Plus className="h-4 w-4" />
              <span>{t.reminders.newReminder}</span>
            </button>
          </>
        }
      />

      {/* Filters */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5 rounded-xl border border-slate-200 bg-white p-1">
          {STATUS_OPTIONS.map((st) => (
            <button
              key={st || "ALL"}
              type="button"
              onClick={() => updateFilters(st, triggerParam)}
              className={`rounded-lg px-2.5 py-1.5 text-xs font-semibold transition ${
                statusParam === st
                  ? "bg-indigo-50 text-indigo-700"
                  : "text-slate-600 hover:text-slate-900"
              }`}
            >
              {st ? t.enums.notificationStatus[st] : t.common.all}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            value={modeParam}
            onChange={(e) => updateFilters(statusParam, triggerParam, e.target.value)}
            className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">{t.reminders.modeFilterAll}</option>
            <option value="whatsapp">{t.reminders.modeFilterWhatsapp}</option>
            <option value="external">{t.reminders.modeFilterExternal}</option>
          </select>

          <select
            value={triggerParam}
            onChange={(e) => updateFilters(statusParam, e.target.value)}
            className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">{t.reminders.triggerType}: {t.common.all}</option>
            <option value="MANUAL">{t.enums.reminderTriggerType.MANUAL}</option>
            <option value="AUTOMATIC">{t.enums.reminderTriggerType.AUTOMATIC}</option>
          </select>
        </div>
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : reminders.length === 0 ? (
        <EmptyState
          title={t.common.noData}
          icon={<BellRing className="h-6 w-6" />}
          action={
            <button
              type="button"
              onClick={() => openCreateModal()}
              disabled={customers.length === 0}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <Plus className="h-4 w-4" />
              <span>{t.reminders.newReminder}</span>
            </button>
          }
        />
      ) : (
        <div className="space-y-4">
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.reminders.customer}</th>
                    <th className="px-4 py-3.5">{t.reminders.channel}</th>
                    <th className="px-4 py-3.5">{t.reminders.triggerType}</th>
                    <th className="px-4 py-3.5">{t.common.status}</th>
                    <th className="px-4 py-3.5">{t.reminders.message}</th>
                    <th className="px-4 py-3.5">{t.reminders.scheduledAt}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {pagedReminders.map((r) => (
                    <tr key={r.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-3.5 font-semibold text-slate-900">
                        <div className="flex items-center gap-2.5">
                          {(() => {
                            const cust = customerMap.get(r.customerId);
                            const custName = cust?.name || r.customerId.slice(0, 8);
                            return (
                              <>
                                <CustomerAvatar
                                  customerId={r.customerId}
                                  name={custName}
                                  photo={cust?.photo}
                                  updatedAt={cust?.updatedAt}
                                  size="sm"
                                />
                                <span>{custName}</span>
                              </>
                            );
                          })()}
                        </div>
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="notificationChannel" value={r.channel} />
                      </td>
                      <td className="px-4 py-3.5 text-xs font-medium text-slate-600">
                        {t.enums.reminderTriggerType[r.triggerType]}
                      </td>
                      <td className="px-4 py-3.5">
                        <EnumBadge category="notificationStatus" value={r.status} />
                      </td>
                      <td className="max-w-xs truncate px-4 py-3.5 text-slate-600">
                        {r.message}
                      </td>
                      <td className="px-4 py-3.5 text-slate-500">
                        {r.scheduledAt
                          ? formatDateTime(r.scheduledAt, locale)
                          : formatDateTime(r.createdAt, locale)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          {(r.status === "PENDING" || r.status === "FAILED") &&
                            (r.external ? (
                              <button
                                type="button"
                                onClick={() => {
                                  setMarkSentTarget(r);
                                  setMarkSentNotes("");
                                }}
                                disabled={acting}
                                title={t.reminders.markAsSent}
                                className="inline-flex items-center gap-1 rounded-lg bg-violet-50 px-2.5 py-1.5 text-xs font-semibold text-violet-700 hover:bg-violet-100"
                              >
                                <CheckCircle2 className="h-3.5 w-3.5" />
                                <span>{t.reminders.markAsSent}</span>
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => void handleSendNow(r)}
                                disabled={acting}
                                title={t.reminders.sendNow}
                                className="inline-flex items-center gap-1 rounded-lg bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                              >
                                <Send className="h-3.5 w-3.5" />
                                <span>{t.reminders.sendNow}</span>
                              </button>
                            ))}
                          {r.status === "PENDING" && (
                            <button
                              type="button"
                              onClick={() => openEditModal(r)}
                              title={t.common.edit}
                              className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-900"
                            >
                              <Edit2 className="h-4 w-4" />
                            </button>
                          )}
                          {r.status !== "CANCELLED" &&
                            r.status !== "SENT" &&
                            r.status !== "DELIVERED" &&
                            r.status !== "READ" && (
                              <button
                                type="button"
                                onClick={() => setCancelTarget(r)}
                                title={t.reminders.cancelReminder}
                                className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                              >
                                <XCircle className="h-4 w-4" />
                              </button>
                            )}
                          <button
                            type="button"
                            onClick={() => void openDetails(r)}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            <span>{t.common.details}</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {pagedReminders.map((r) => (
              <div
                key={r.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-semibold text-slate-900">
                      {customerMap.get(r.customerId)?.name || r.customerId.slice(0, 8)}
                    </p>
                    <p className="text-xs text-slate-500">
                      {t.enums.reminderTriggerType[r.triggerType]} ·{" "}
                      {formatDateTime(r.scheduledAt || r.createdAt, locale)}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-1.5">
                    <EnumBadge category="notificationChannel" value={r.channel} />
                    <EnumBadge category="notificationStatus" value={r.status} />
                  </div>
                </div>
                <p className="mt-2 line-clamp-2 text-xs text-slate-600">{r.message}</p>
                <div className="mt-3 flex flex-wrap justify-end gap-2">
                  {(r.status === "PENDING" || r.status === "FAILED") &&
                    (r.external ? (
                      <button
                        type="button"
                        onClick={() => {
                          setMarkSentTarget(r);
                          setMarkSentNotes("");
                        }}
                        className="rounded-lg bg-violet-600 px-3 py-1.5 text-xs font-semibold text-white"
                      >
                        {t.reminders.markAsSent}
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => void handleSendNow(r)}
                        className="rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white"
                      >
                        {t.reminders.sendNow}
                      </button>
                    ))}
                  <button
                    type="button"
                    onClick={() => void openDetails(r)}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700"
                  >
                    {t.common.details}
                  </button>
                </div>
              </div>
            ))}
          </div>

          {/* Pagination */}
          {totalPages > 1 && (
            <div className="flex items-center justify-between rounded-2xl border border-slate-200 bg-white px-4 py-3 text-xs text-slate-600">
              <span>
                {t.common.page} {page} {t.common.of} {totalPages} ({reminders.length})
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page <= 1}
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                  className="rounded-lg border border-slate-200 px-3 py-1.5 font-semibold disabled:opacity-40"
                >
                  {t.common.previous}
                </button>
                <button
                  type="button"
                  disabled={page >= totalPages}
                  onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                  className="rounded-lg border border-slate-200 px-3 py-1.5 font-semibold disabled:opacity-40"
                >
                  {t.common.next}
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Create / Edit Modal */}
      <Modal
        open={modalOpen}
        onClose={closeModal}
        title={editing ? t.reminders.editReminder : t.reminders.newReminder}
        size="lg"
        footer={
          <>
            <button
              type="button"
              onClick={closeModal}
              disabled={submitting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="reminder-form"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="reminder-form" onSubmit={handleSave} className="space-y-4">
          {!editing && (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <FormField label={t.reminders.customer} error={fieldErrors.customerId} required>
                <select
                  required
                  value={customerId}
                  onChange={(e) => setCustomerId(e.target.value)}
                  className={inputClassName}
                >
                  {customers.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </FormField>

              <FormField label={t.reminders.installment} hint={t.common.optional}>
                <select
                  value={installmentId}
                  onChange={(e) => setInstallmentId(e.target.value)}
                  className={inputClassName}
                >
                  <option value="">{t.common.none}</option>
                  {installments
                    .filter((i) => i.status !== "PAID")
                    .map((i) => (
                      <option key={i.id} value={i.id}>
                        #{i.installmentNumber} · {formatCurrency(i.outstandingBalance)} (
                        {formatDate(i.dueDate, locale)})
                      </option>
                    ))}
                </select>
              </FormField>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.reminders.channel}>
              <select
                value={channel}
                onChange={(e) => setChannel(e.target.value as NotificationChannel)}
                className={inputClassName}
              >
                {CHANNELS.map((ch) => (
                  <option key={ch} value={ch}>
                    {t.enums.notificationChannel[ch]}
                  </option>
                ))}
              </select>
            </FormField>

            <FormField label={t.reminders.scheduledAt} hint={t.common.optional}>
              <input
                type="datetime-local"
                value={scheduledAt}
                onChange={(e) => setScheduledAt(e.target.value)}
                className={inputClassName}
              />
            </FormField>
          </div>

          {channel !== "WHATSAPP" && (
            <div className="rounded-xl border border-violet-200 bg-violet-50 px-3.5 py-2.5 text-xs text-violet-900">
              {t.reminders.externalHelp}
            </div>
          )}

          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <label className="text-xs font-semibold uppercase tracking-wide text-slate-600">
                {t.reminders.message} <span className="text-rose-500">*</span>
              </label>
              <button
                type="button"
                onClick={applyTemplate}
                className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
              >
                {t.reminders.insertTemplate}
              </button>
            </div>
            <textarea
              rows={4}
              required
              maxLength={4000}
              value={message}
              onChange={(e) => setMessage(e.target.value)}
              className={inputClassName}
            />
            {fieldErrors.message && (
              <p className="text-xs font-medium text-rose-600">{fieldErrors.message}</p>
            )}
          </div>

          {!editing && (
            <label className="flex cursor-pointer items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs font-semibold text-slate-700">
              <input
                type="checkbox"
                checked={sendImmediately}
                onChange={(e) => setSendImmediately(e.target.checked)}
                className="h-4 w-4 rounded border-slate-300 text-indigo-600"
              />
              <span>
                {channel === "WHATSAPP"
                  ? t.reminders.sendImmediately
                  : t.reminders.markSentImmediately}
              </span>
            </label>
          )}

          {/* Attachments */}
          <FileUploadDropzone
            existingAttachments={existingAttachments}
            pendingFiles={pendingFiles}
            onAddFiles={handleAddFiles}
            onRemovePendingFile={handleRemovePendingFile}
            onReplacePendingFile={handleReplacePendingFile}
            onRemoveExistingAttachment={editing ? handleRemoveExistingAttachment : undefined}
            onViewExisting={
              editing
                ? (att) => void handleViewAttachment(editing.id, att)
                : undefined
            }
            onDownloadExisting={
              editing
                ? (att) => void handleDownloadAttachment(editing.id, att)
                : undefined
            }
            uploadProgress={uploadProgress}
            disabled={submitting}
          />
        </form>
      </Modal>

      {/* Detail & Deliveries Modal */}
      <Modal
        open={Boolean(detailTarget)}
        onClose={() => setDetailTarget(null)}
        title={t.common.details}
        subtitle={
          detailTarget
            ? `${customerMap.get(detailTarget.customerId)?.name || ""} · ${t.enums.notificationChannel[detailTarget.channel]}`
            : undefined
        }
        size="lg"
        footer={
          detailTarget && (
            <>
              {(detailTarget.status === "PENDING" || detailTarget.status === "FAILED") &&
                (detailTarget.external ? (
                  <button
                    type="button"
                    onClick={() => {
                      setMarkSentTarget(detailTarget);
                      setMarkSentNotes("");
                    }}
                    disabled={acting}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-violet-600 px-4 py-2 text-sm font-semibold text-white hover:bg-violet-700"
                  >
                    <CheckCircle2 className="h-4 w-4" />
                    <span>{t.reminders.markAsSent}</span>
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => void handleSendNow(detailTarget)}
                    disabled={acting}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700"
                  >
                    <Send className="h-4 w-4" />
                    <span>{t.reminders.sendNow}</span>
                  </button>
                ))}
              <button
                type="button"
                onClick={() => setDetailTarget(null)}
                className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                {t.common.close}
              </button>
            </>
          )
        }
      >
        {detailTarget && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <EnumBadge category="notificationStatus" value={detailTarget.status} />
              <EnumBadge category="notificationChannel" value={detailTarget.channel} />
              <span className="text-xs font-medium text-slate-500">
                {t.reminders.retries}: {detailTarget.retryCount}/{detailTarget.maxRetries}
              </span>
            </div>

            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-sm text-slate-800 whitespace-pre-wrap">
              {detailTarget.message}
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => void handleCopyMessage(detailTarget.message)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <Copy className="h-3.5 w-3.5" />
                <span>{t.reminders.copyMessage}</span>
              </button>
              {detailTarget.external &&
                (() => {
                  const waUrl = buildExternalWhatsAppUrl(
                    customerMap.get(detailTarget.customerId)?.whatsapp,
                    detailTarget.message
                  );
                  return waUrl ? (
                    <a
                      href={waUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                    >
                      <ExternalLink className="h-3.5 w-3.5" />
                      <span>{t.reminders.openExternalWhatsapp}</span>
                    </a>
                  ) : null;
                })()}
            </div>

            {detailTarget.errorMessage && (
              <div className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700">
                {detailTarget.errorMessage}
              </div>
            )}

            {detailTarget.attachments.length > 0 && (
              <div>
                <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">
                  {t.reminders.attachments}
                </h4>
                <div className="space-y-1.5">
                  {detailTarget.attachments.map((att) => (
                    <div
                      key={att.id}
                      className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 px-3 py-2 text-xs"
                    >
                      <div className="flex min-w-0 items-center gap-2.5">
                        <FileText className="h-4 w-4 shrink-0 text-indigo-600" />
                        <div className="min-w-0">
                          <p className="truncate font-semibold text-slate-900">
                            {att.fileName}
                          </p>
                          <p className="text-[11px] text-slate-500">
                            {att.fileType} · {formatFileSize(att.fileSize)}
                          </p>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1.5">
                        <button
                          type="button"
                          disabled={attachmentActionId === att.id}
                          onClick={() => void handleViewAttachment(detailTarget.id, att)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                        >
                          <Eye className="h-3.5 w-3.5" />
                          <span>{t.reminders.viewAttachment}</span>
                        </button>
                        <button
                          type="button"
                          disabled={attachmentActionId === att.id}
                          onClick={() => void handleDownloadAttachment(detailTarget.id, att)}
                          className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
                        >
                          <Download className="h-3.5 w-3.5" />
                          <span>{t.reminders.downloadAttachment}</span>
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div>
              <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">
                {t.reminders.deliveries}
              </h4>
              {loadingDeliveries ? (
                <p className="text-xs text-slate-500">{t.common.loading}</p>
              ) : deliveries.length === 0 ? (
                <p className="text-xs text-slate-500">{t.reminders.noDeliveries}</p>
              ) : (
                <div className="space-y-2">
                  {deliveries.map((d) => (
                    <div
                      key={d.id}
                      className="rounded-xl border border-slate-200 p-3 text-xs space-y-1"
                    >
                      <div className="flex items-center justify-between">
                        <span className="font-semibold text-slate-800">
                          {t.reminders.attempt} #{d.attemptNumber} · {d.providerName}
                        </span>
                        <EnumBadge category="notificationStatus" value={d.status} />
                      </div>
                      <p className="text-slate-500">
                        {formatDateTime(d.attemptedAt, locale)}
                        {d.externalMessageId ? ` · ID: ${d.externalMessageId}` : ""}
                      </p>
                      {d.providerResponse && (
                        <p className="text-slate-600">{d.providerResponse}</p>
                      )}
                      {d.errorMessage && (
                        <p className="text-rose-600">{d.errorMessage}</p>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(markSentTarget)}
        onClose={() => setMarkSentTarget(null)}
        title={t.reminders.markSentTitle}
        subtitle={
          markSentTarget
            ? `${customerMap.get(markSentTarget.customerId)?.name || ""} · ${t.enums.notificationChannel[markSentTarget.channel]}`
            : undefined
        }
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setMarkSentTarget(null)}
              disabled={acting}
              className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="mark-sent-form"
              disabled={acting}
              className="inline-flex items-center gap-1.5 rounded-xl bg-violet-600 px-4 py-2 text-sm font-semibold text-white hover:bg-violet-700 disabled:opacity-50"
            >
              <CheckCircle2 className="h-4 w-4" />
              <span>{t.reminders.markAsSent}</span>
            </button>
          </>
        }
      >
        {markSentTarget && (
          <form id="mark-sent-form" onSubmit={handleMarkSent} className="space-y-4">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs text-slate-700 whitespace-pre-wrap">
              {markSentTarget.message}
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => void handleCopyMessage(markSentTarget.message)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <Copy className="h-3.5 w-3.5" />
                <span>{t.reminders.copyMessage}</span>
              </button>
              {(() => {
                const waUrl = buildExternalWhatsAppUrl(
                  customerMap.get(markSentTarget.customerId)?.whatsapp,
                  markSentTarget.message
                );
                return waUrl ? (
                  <a
                    href={waUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    <span>{t.reminders.openExternalWhatsapp}</span>
                  </a>
                ) : null;
              })()}
            </div>

            <FormField label={t.reminders.markSentNotesLabel}>
              <textarea
                rows={3}
                maxLength={1000}
                value={markSentNotes}
                onChange={(e) => setMarkSentNotes(e.target.value)}
                placeholder={t.reminders.markSentNotesPlaceholder}
                className={inputClassName}
              />
            </FormField>
          </form>
        )}
      </Modal>

      <ConfirmDialog
        open={Boolean(cancelTarget)}
        onClose={() => setCancelTarget(null)}
        onConfirm={handleCancelReminder}
        title={t.reminders.cancelReminderTitle}
        message={t.reminders.cancelReminderMessage}
        confirmLabel={t.reminders.cancelReminder}
        loading={acting}
      />

      {/* Attachment Preview Modal */}
      <Modal
        open={Boolean(previewAttachment)}
        onClose={closePreviewModal}
        title={previewAttachment?.fileName || t.reminders.attachmentPreviewTitle}
        size="lg"
        footer={
          previewAttachment && (
            <>
              <button
                type="button"
                onClick={() => {
                  void saveBlobFile({
                    blob: previewAttachment.blob,
                    defaultFileName: previewAttachment.fileName,
                    mimeType: previewAttachment.contentType,
                    title: t.reminders.downloadAttachment,
                  })
                    .then((res) => {
                      if (res.status === "saved") {
                        toast.success(t.reminders.attachmentSavedToast);
                      }
                    })
                    .catch((err) => {
                      toast.error(
                        err instanceof ApiError ? err.message : t.common.unexpectedError
                      );
                    });
                }}
                className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
              >
                <Download className="h-4 w-4" />
                <span>{t.reminders.downloadAttachment}</span>
              </button>
              <button
                type="button"
                onClick={closePreviewModal}
                className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                {t.common.close}
              </button>
            </>
          )
        }
      >
        {previewAttachment &&
          (previewAttachment.contentType.startsWith("image/") ? (
            <div className="flex max-h-[70vh] items-center justify-center overflow-auto rounded-xl bg-slate-50 p-3">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={previewAttachment.url}
                alt={previewAttachment.fileName}
                className="max-h-[64vh] max-w-full rounded-lg object-contain"
              />
            </div>
          ) : (
            <iframe
              src={previewAttachment.url}
              title={previewAttachment.fileName}
              className="h-[68vh] w-full rounded-xl border border-slate-200"
            />
          ))}
      </Modal>
    </AppShell>
  );
}

export default function RemindersPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <RemindersContent />
    </Suspense>
  );
}
