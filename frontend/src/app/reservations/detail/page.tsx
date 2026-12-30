"use client";

import React, { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ArrowLeft,
  CheckCircle2,
  CreditCard,
  DollarSign,
  Edit3,
  Lock,
  PackageCheck,
  Percent,
  Plus,
  RotateCcw,
  SlidersHorizontal,
  Sparkles,
  Trash2,
  Wallet,
  XCircle,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { KpiCard } from "@/components/ui/KpiCard";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Modal } from "@/components/ui/Modal";
import { CustomerAvatar } from "@/components/ui/CustomerAvatar";
import { EnumBadge } from "@/components/ui/StatusBadge";
import { PdfShareActions } from "@/components/pdf/PdfShareActions";
import { InstallmentScheduleConfigurator } from "@/components/installments/InstallmentScheduleConfigurator";
import {
  RegisterPaymentModal,
  type PayableInstallmentTarget,
} from "@/components/payments/RegisterPaymentModal";
import { CurrencyInput } from "@/components/ui/CurrencyInput";
import { centsToApiNumber, decimalToCents, formatBrlFromCents } from "@/lib/currency";
import { customersApi, reservationsApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  buildReconfigurationSchedulePreview,
  buildReconfigurationSubmissionPayload,
  clampPaymentDay,
  partitionInstallmentsForReconfiguration,
  type FlexibleInstallmentDraft,
  type HistoricalInstallmentItem,
  type InstallmentConfigurationMode,
} from "@/lib/installment-schedule";
import {
  formatAddressLine,
  formatCpf,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatPhone,
  formatReferenceNumber,
  formatReservationInstallmentLabel,
  formatReservationPaymentLabel,
  formatSaleInstallmentLabel,
  formatSalePaymentLabel,
  isDirectSalleRecord,
  isSalleRecord,
  toIsoInstantFromLocalInput,
  toLocalDateTimeInputValue,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type {
  CustomerResponse,
  PaymentMethod,
  ReservationInstallmentResponse,
  ReservationPaymentResponse,
  ReservationResponse,
} from "@/types/api";

const PAYMENT_METHODS: PaymentMethod[] = [
  "PIX",
  "CASH",
  "CREDIT_CARD",
  "DEBIT_CARD",
  "BANK_TRANSFER",
  "OTHER",
];

function ReservationDetailContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const reservationId = searchParams.get("id") || "";
  const { locale, t } = useLocale();
  const toast = useToast();

  const [reservation, setReservation] = useState<ReservationResponse | null>(null);
  const [customer, setCustomer] = useState<CustomerResponse | null>(null);
  const [loadedKey, setLoadedKey] = useState<string | null>(null);
  const [reloading, setReloading] = useState(false);
  const shouldFetch = Boolean(reservationId);
  const loading = reloading || (shouldFetch && loadedKey !== reservationId);

  // Payment modal state (uses unified RegisterPaymentModal)
  const [payModalTarget, setPayModalTarget] = useState<PayableInstallmentTarget | null>(null);

  // Add installment modal state
  const [addInstOpen, setAddInstOpen] = useState(false);
  const [addInstAmountCents, setAddInstAmountCents] = useState<number | null>(null);
  const [addInstDueDate, setAddInstDueDate] = useState("");
  const [addInstDescription, setAddInstDescription] = useState("");
  const [addInstSubmitting, setAddInstSubmitting] = useState(false);

  // Configure flexible installment schedule modal state
  const [scheduleOpen, setScheduleOpen] = useState(false);
  const [schedMode, setSchedMode] = useState<InstallmentConfigurationMode>("EQUAL");
  const [schedCount, setSchedCount] = useState("2");
  const [schedFirstDueDate, setSchedFirstDueDate] = useState("");
  const [schedPaymentDay, setSchedPaymentDay] = useState("15");
  const [schedDrafts, setSchedDrafts] = useState<FlexibleInstallmentDraft[]>([]);
  const [schedPreserved, setSchedPreserved] = useState<HistoricalInstallmentItem[]>([]);
  const [schedDpCents, setSchedDpCents] = useState<number | null>(null);
  const [schedDpDate, setSchedDpDate] = useState("");
  const [schedDpMethod, setSchedDpMethod] = useState<PaymentMethod>("PIX");
  const [schedSubmitting, setSchedSubmitting] = useState(false);

  // Edit modal state
  const [editOpen, setEditOpen] = useState(false);
  const [editExpectedDate, setEditExpectedDate] = useState("");
  const [editItemPrices, setEditItemPrices] = useState<Record<string, number | null>>({});
  const [editNotes, setEditNotes] = useState("");
  const [editSubmitting, setEditSubmitting] = useState(false);

  // Cancel / delete dialogs
  const [cancelOpen, setCancelOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [saleNameEdit, setSaleNameEdit] = useState<{
    sourceName: string;
    value: string;
  } | null>(null);
  const [savingSaleName, setSavingSaleName] = useState(false);
  const [lifecycleLoading, setLifecycleLoading] = useState(false);

  // Refund / delete / correct payment dialogs
  const [refundPaymentTarget, setRefundPaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [deletePaymentTarget, setDeletePaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [paymentActionReason, setPaymentActionReason] = useState("");
  const [paymentActionLoading, setPaymentActionLoading] = useState(false);

  const [correctPaymentTarget, setCorrectPaymentTarget] =
    useState<ReservationPaymentResponse | null>(null);
  const [corrInstallmentId, setCorrInstallmentId] = useState("");
  const [corrAmountCents, setCorrAmountCents] = useState<number | null>(null);
  const [corrMethod, setCorrMethod] = useState<PaymentMethod>("PIX");
  const [corrDate, setCorrDate] = useState("");
  const [corrReference, setCorrReference] = useState("");
  const [corrNotes, setCorrNotes] = useState("");
  const [corrSubmitting, setCorrSubmitting] = useState(false);

  const fetchReservation = useCallback(
    async (isActive: () => boolean = () => true) => {
      if (!reservationId) return;
      try {
        const res = await reservationsApi.getById(reservationId);
        if (!isActive()) return;
        setReservation(res);
        try {
          const cust = await customersApi.get(res.customerId);
          if (!isActive()) return;
          setCustomer(cust);
        } catch {
          if (!isActive()) return;
          setCustomer(null);
        }
      } catch (err) {
        if (!isActive()) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (isActive()) {
          setLoadedKey(reservationId);
        }
      }
    },
    [reservationId, toast, t.common.unexpectedError]
  );

  useEffect(() => {
    if (!shouldFetch) return;
    let active = true;
    async function load() {
      try {
        const res = await reservationsApi.getById(reservationId);
        if (!active) return;
        setReservation(res);
        try {
          const cust = await customersApi.get(res.customerId);
          if (!active) return;
          setCustomer(cust);
        } catch {
          if (!active) return;
          setCustomer(null);
        }
      } catch (err) {
        if (!active) return;
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        if (active) {
          setLoadedKey(reservationId);
        }
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [reservationId, shouldFetch, toast, t.common.unexpectedError]);

  const loadReservation = useCallback(async () => {
    if (!reservationId) return;
    setReloading(true);
    try {
      await fetchReservation();
    } finally {
      setReloading(false);
    }
  }, [fetchReservation, reservationId]);

  const openPaymentModal = (targetInstallment?: ReservationInstallmentResponse) => {
    if (!reservation) return;
    setPayModalTarget({
      reservation,
      installmentId: targetInstallment?.id,
      installmentNumber: targetInstallment?.installmentNumber,
      outstandingBalance: targetInstallment
        ? Number(targetInstallment.outstandingBalance)
        : Number(reservation.outstandingBalance),
      customerName: reservation.customerName,
    });
  };

  const openAddInstallmentModal = () => {
    setAddInstAmountCents(null);
    setAddInstDueDate("");
    setAddInstDescription("");
    setAddInstOpen(true);
  };

  const openScheduleModal = () => {
    if (!reservation) return;
    const partition = partitionInstallmentsForReconfiguration({
      totalSaleAmount: Number(reservation.totalAmount),
      totalRecordedPayments: Number(reservation.paidAmount ?? 0),
      installments: (reservation.installments ?? []).map((inst) => ({
        id: inst.id,
        installmentNumber: inst.installmentNumber,
        amount: Number(inst.amount),
        originalAmount:
          inst.originalAmount != null
            ? Number(inst.originalAmount)
            : Number(inst.amount),
        paidAmount: Number(inst.paidAmount ?? 0),
        outstandingBalance: Number(inst.outstandingBalance ?? 0),
        dueDate: inst.dueDate ?? null,
        description: inst.description ?? null,
        manualAmount: Boolean(inst.manualAmount),
      })),
      paymentDay: clampPaymentDay(Number(reservation.paymentDay ?? 15)),
    });
    const anyUnpaidManual = partition.unpaidDrafts.some((d) => d.manualAmount);
    const initialMode: InstallmentConfigurationMode = anyUnpaidManual
      ? "CUSTOM"
      : "EQUAL";
    const firstUnpaidDueDate =
      partition.unpaidDrafts.find((d) => Boolean(d.dueDate))?.dueDate ?? "";
    const initialDay = String(reservation.paymentDay ?? 15);
    const now = new Date();
    const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;
    setSchedPreserved(partition.preservedHistoricalInstallments);
    setSchedMode(initialMode);
    setSchedFirstDueDate(firstUnpaidDueDate);
    setSchedPaymentDay(initialDay);
    setSchedDrafts(partition.unpaidDrafts);
    setSchedCount(String(Math.max(1, partition.unpaidDrafts.length)));
    setSchedDpCents(null);
    setSchedDpDate(todayStr);
    setSchedDpMethod("PIX");
    setScheduleOpen(true);
  };

  const existingDownPayment = useMemo(() => {
    if (!reservation) return null;
    return (
      (reservation.payments ?? []).find(
        (p) => p.status === "CONFIRMED" && Boolean(p.downPayment)
      ) ?? null
    );
  }, [reservation]);

  const scheduleModalPreview = useMemo(() => {
    const totalNum = reservation ? Number(reservation.totalAmount) : 0;
    const paidNum = reservation ? Number(reservation.paidAmount ?? 0) : 0;
    const additionalDpNum =
      !existingDownPayment && schedDpCents !== null
        ? centsToApiNumber(schedDpCents)
        : 0;
    const cnt = Math.max(1, Math.min(120, Number.parseInt(schedCount || "1", 10) || 1));
    return buildReconfigurationSchedulePreview({
      totalSaleAmount: totalNum,
      totalRecordedPayments: paidNum,
      preservedInstallments: schedPreserved,
      mode: schedMode,
      installmentCount: schedMode === "EQUAL" ? cnt : schedDrafts.length || cnt,
      drafts: schedDrafts,
      firstDueDate: schedFirstDueDate,
      paymentDay: clampPaymentDay(Number(schedPaymentDay) || 15),
      additionalDownPaymentAmount: additionalDpNum,
    });
  }, [
    reservation,
    existingDownPayment,
    schedDpCents,
    schedPreserved,
    schedMode,
    schedCount,
    schedDrafts,
    schedFirstDueDate,
    schedPaymentDay,
  ]);
  const scheduleModalCalc = scheduleModalPreview.newOutstandingCalculation;

  const handleSaveSchedule = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;
    if (!scheduleModalPreview.valid) {
      toast.error(
        scheduleModalPreview.downPaymentError === "EXCEEDS_REMAINING_BALANCE"
          ? t.reservations.downPaymentExceedsRemainingError
          : scheduleModalPreview.downPaymentError === "NEGATIVE_DOWN_PAYMENT"
            ? t.reservations.downPaymentNegativeError
            : t.reservations.scheduleValidationBlockedToast
      );
      return;
    }

    const additionalDpNum =
      !existingDownPayment && schedDpCents !== null && schedDpCents > 0
        ? centsToApiNumber(schedDpCents)
        : null;

    setSchedSubmitting(true);
    try {
      const payload = buildReconfigurationSubmissionPayload({
        mode: schedMode,
        firstDueDate: schedFirstDueDate,
        paymentDay: Number(schedPaymentDay),
        preservedInstallmentIds: schedPreserved.map((p) => p.id),
        newOutstandingInstallments: scheduleModalCalc.installments,
        downPaymentAmount: additionalDpNum,
        downPaymentMethod: additionalDpNum ? schedDpMethod : null,
        downPaymentDate:
          additionalDpNum && schedDpDate
            ? new Date(`${schedDpDate}T12:00:00`).toISOString()
            : null,
        isFullyPaidWithDownPayment: scheduleModalPreview.isFullyPaidWithDownPayment,
      });
      const updated = await reservationsApi.updateInstallmentSchedule(
        reservation.id,
        {
          ...payload,
          downPaymentMethod: payload.downPaymentMethod as PaymentMethod | null | undefined,
        }
      );
      setReservation(updated);
      toast.success(t.reservations.scheduleSavedToast);
      setScheduleOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSchedSubmitting(false);
    }
  };

  const openCorrectPaymentModal = (payment: ReservationPaymentResponse) => {
    setCorrectPaymentTarget(payment);
    setCorrInstallmentId(payment.reservationInstallmentId || "");
    setCorrAmountCents(decimalToCents(payment.amount));
    setCorrMethod(payment.paymentMethod);
    setCorrDate(toLocalDateTimeInputValue(payment.paymentDate));
    setCorrReference(payment.transactionReference || "");
    setCorrNotes(payment.notes || "");
  };

  const handleCorrectPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation || !correctPaymentTarget) return;

    if (corrAmountCents === null || corrAmountCents <= 0) {
      toast.error(t.reservations.validationPaymentPositive);
      return;
    }

    setCorrSubmitting(true);
    try {
      await reservationsApi.deletePayment(reservation.id, correctPaymentTarget.id);
      await reservationsApi.recordPayment(reservation.id, {
        reservationInstallmentId: corrInstallmentId || null,
        amount: centsToApiNumber(corrAmountCents),
        paymentMethod: corrMethod,
        paymentDate: toIsoInstantFromLocalInput(corrDate) ?? undefined,
        transactionReference: corrReference.trim() || null,
        notes: corrNotes.trim() || null,
      });
      toast.success(t.reservations.paymentCorrectedToast);
      setCorrectPaymentTarget(null);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      await loadReservation();
    } finally {
      setCorrSubmitting(false);
    }
  };

  const editComputedTotalCents = useMemo(() => {
    if (!reservation) return 0;
    return reservation.items.reduce((acc, item) => {
      const priceCents = editItemPrices[item.id];
      if (priceCents === null || priceCents === undefined || priceCents < 0) return acc;
      return acc + priceCents * item.quantity;
    }, 0);
  }, [reservation, editItemPrices]);

  const openEditModal = () => {
    if (!reservation) return;
    setEditExpectedDate(reservation.expectedDeliveryDate || "");
    const nextPrices: Record<string, number | null> = {};
    for (const item of reservation.items) {
      nextPrices[item.id] = decimalToCents(item.finalUnitPrice ?? item.unitPrice);
    }
    setEditItemPrices(nextPrices);
    setEditNotes(reservation.notes || "");
    setEditOpen(true);
  };

  const handleAddInstallment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;

    if (addInstAmountCents === null || addInstAmountCents <= 0) {
      toast.error(t.reservations.validationInstallmentAmountPositive);
      return;
    }

    setAddInstSubmitting(true);
    try {
      await reservationsApi.addInstallment(reservation.id, {
        amount: centsToApiNumber(addInstAmountCents),
        dueDate: addInstDueDate || null,
        description: addInstDescription.trim() || null,
        manualAmount: true,
      });
      toast.success(t.reservations.installmentAddedToast);
      setAddInstOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setAddInstSubmitting(false);
    }
  };

  const handleEditSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation) return;

    for (const item of reservation.items) {
      const priceCents = editItemPrices[item.id];
      if (priceCents === null || priceCents === undefined || priceCents < 0) {
        toast.error(t.reservations.validationItemFinalPriceRequired);
        return;
      }
    }
    if (editComputedTotalCents <= 0) {
      toast.error(t.reservations.validationTotalPositive);
      return;
    }

    setEditSubmitting(true);
    try {
      await reservationsApi.update(reservation.id, {
        expectedDeliveryDate: editExpectedDate || null,
        totalAmount: Number(centsToApiNumber(editComputedTotalCents).toFixed(2)),
        items: reservation.items.map((item) => ({
          id: item.id,
          finalUnitPrice: Number(centsToApiNumber(editItemPrices[item.id] ?? 0).toFixed(2)),
        })),
        notes: editNotes.trim() || null,
      });
      toast.success(t.reservations.updatedToast);
      setEditOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setEditSubmitting(false);
    }
  };

  const handleStatusTransition = async (
    targetStatus: "CONFIRMED" | "SALLE" | "CANCELLED",
    successMessage: string
  ) => {
    if (!reservation) return;
    setLifecycleLoading(true);
    try {
      const updated = await reservationsApi.updateStatus(reservation.id, {
        status: targetStatus,
      });
      setReservation(updated);
      toast.success(successMessage);
      setCancelOpen(false);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setLifecycleLoading(false);
    }
  };

  const handleCancelReservation = async () => {
    await handleStatusTransition("CANCELLED", t.reservations.cancelledToast);
  };

  const handleDeleteCancelled = async () => {
    if (!reservation) return;
    setDeleting(true);
    try {
      await reservationsApi.delete(reservation.id);
      toast.success(t.reservations.deletedToast);
      setDeleteOpen(false);
      router.push("/reservations");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeleting(false);
    }
  };

  const serverSaleName = reservation?.saleName ?? "";
  const saleNameDraft =
    saleNameEdit && saleNameEdit.sourceName === serverSaleName
      ? saleNameEdit.value
      : serverSaleName;

  const handleSaveSaleName = async () => {
    if (!reservation) return;
    const trimmed = saleNameDraft.trim();
    if (!trimmed) return;
    setSavingSaleName(true);
    try {
      const updated = await reservationsApi.updateName(reservation.id, {
        saleName: trimmed,
        customName: true,
      });
      setReservation(updated);
      setSaleNameEdit(null);
      toast.success(t.reservations.saleNameSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingSaleName(false);
    }
  };

  const handleUseDefaultSaleName = async () => {
    if (!reservation) return;
    setSavingSaleName(true);
    try {
      const updated = await reservationsApi.updateName(reservation.id, {
        customName: false,
      });
      setReservation(updated);
      setSaleNameEdit(null);
      toast.success(t.reservations.saleNameSavedToast);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setSavingSaleName(false);
    }
  };

  const handleRefundPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reservation || !refundPaymentTarget) return;

    setPaymentActionLoading(true);
    try {
      await reservationsApi.refundPayment(reservation.id, refundPaymentTarget.id, {
        notes: paymentActionReason.trim() || null,
      });
      toast.success(t.reservations.paymentRefundedToast);
      setRefundPaymentTarget(null);
      setPaymentActionReason("");
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaymentActionLoading(false);
    }
  };

  const handleDeletePayment = async () => {
    if (!reservation || !deletePaymentTarget) return;

    setPaymentActionLoading(true);
    try {
      await reservationsApi.deletePayment(reservation.id, deletePaymentTarget.id);
      toast.success(t.reservations.paymentDeletedToast);
      setDeletePaymentTarget(null);
      await loadReservation();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setPaymentActionLoading(false);
    }
  };

  const isTerminal =
    reservation !== null && reservation.status === "CANCELLED";
  const allowedTransitions = reservation?.allowedTransitions ?? [];
  const canConfirm = reservation !== null && allowedTransitions.includes("CONFIRMED");
  const canConvertToSalle = reservation !== null && allowedTransitions.includes("SALLE");
  const canPay =
    reservation !== null && !isTerminal && Number(reservation.outstandingBalance) > 0;
  const canEdit = reservation !== null && !isTerminal;
  const canCancel = reservation !== null && !isTerminal;

  const isSalle = reservation !== null && isSalleRecord(reservation);
  const isDirectSalle = reservation !== null && isDirectSalleRecord(reservation);

  const formatInstLabel = (inst: {
    reservationNumber?: number | null;
    installmentNumber?: number | null;
    totalInstallments?: number | null;
  }) => {
    if (!reservation) return "";
    if (isSalle) {
      return formatSaleInstallmentLabel(
        {
          saleNumber: inst.reservationNumber ?? reservation.reservationNumber,
          saleId: reservation.id,
          installmentNumber: inst.installmentNumber,
          totalInstallments: inst.totalInstallments ?? reservation.installments?.length,
        },
        locale
      );
    }
    return formatReservationInstallmentLabel(
      {
        reservationNumber: inst.reservationNumber ?? reservation.reservationNumber,
        reservationId: reservation.id,
        installmentNumber: inst.installmentNumber,
        totalInstallments: inst.totalInstallments ?? reservation.installments?.length,
      },
      locale
    );
  };

  const formatPayLabel = (payment: {
    reservationNumber?: number | null;
    paymentNumber?: number | null;
    expectedPayments?: number | null;
  }) => {
    if (!reservation) return "";
    if (isSalle) {
      return formatSalePaymentLabel(
        {
          saleNumber: payment.reservationNumber ?? reservation.reservationNumber,
          saleId: reservation.id,
          paymentNumber: payment.paymentNumber,
          expectedPayments: payment.expectedPayments,
        },
        locale
      );
    }
    return formatReservationPaymentLabel(
      {
        reservationNumber: payment.reservationNumber ?? reservation.reservationNumber,
        reservationId: reservation.id,
        paymentNumber: payment.paymentNumber,
        expectedPayments: payment.expectedPayments,
      },
      locale
    );
  };

  const completionPct = reservation
    ? Math.min(100, Math.max(0, Number(reservation.paymentCompletionPercentage || 0)))
    : 0;

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <div className="no-print mb-4">
        <Link
          href="/reservations"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-indigo-600"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>{t.reservations.backToReservations}</span>
        </Link>
      </div>

      {!reservationId ? (
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-600">
          {t.desktop.missingRecordId}
        </div>
      ) : loading && !reservation ? (
        <LoadingSkeleton rows={6} />
      ) : reservation ? (
        <div className="space-y-6">
          <PageHeader
            title={`${isSalle ? t.reservations.salleTitlePrefix : t.reservations.reservationId} ${formatReferenceNumber(
              reservation.reservationNumber,
              reservation.id
            )}`}
            subtitle={`${reservation.customerName} · ${isSalle ? t.reservations.salleDate : t.reservations.reservationDate}: ${formatDate(
              reservation.reservationDate,
              locale
            )}`}
            actions={
              <div className="no-print flex flex-wrap items-center gap-2">
                {canConfirm && (
                  <button
                    type="button"
                    disabled={lifecycleLoading}
                    onClick={() =>
                      handleStatusTransition("CONFIRMED", t.reservations.confirmedToast)
                    }
                    className="inline-flex items-center gap-1.5 rounded-xl bg-sky-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-sky-700 disabled:opacity-60"
                  >
                    <PackageCheck className="h-4 w-4" />
                    <span>{t.reservations.confirmReservation}</span>
                  </button>
                )}
                {canConvertToSalle && (
                  <button
                    type="button"
                    disabled={lifecycleLoading}
                    onClick={() =>
                      handleStatusTransition("SALLE", t.reservations.convertedToSalleToast)
                    }
                    className="inline-flex items-center gap-1.5 rounded-xl bg-violet-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-violet-700 disabled:opacity-60"
                  >
                    <PackageCheck className="h-4 w-4" />
                    <span>{t.reservations.convertToSalle}</span>
                  </button>
                )}
                {canPay && (
                  <button
                    type="button"
                    onClick={() => openPaymentModal()}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white hover:bg-emerald-700"
                  >
                    <CreditCard className="h-4 w-4" />
                    <span>{t.reservations.registerPayment}</span>
                  </button>
                )}
                {canEdit && (
                  <button
                    type="button"
                    onClick={openEditModal}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Edit3 className="h-4 w-4" />
                    <span>{t.common.edit}</span>
                  </button>
                )}
                <PdfShareActions
                  customerPhone={customer?.whatsapp}
                  documentTitle={t.reservations.downloadPdf}
                  defaultFileName={
                    reservation.saleName?.trim()
                      ? `${reservation.saleName.trim().replace(/\.pdf$/i, "")}.pdf`
                      : `${reservation.customerName || "Cliente"} - ${(reservation.items ?? []).map((i) => i.productName).filter(Boolean).join(", ") || "Produto"} - ${new Date().toLocaleDateString("pt-BR").replace(/\//g, "-")}.pdf`
                  }
                  fetchPdf={() => reservationsApi.downloadPdf(reservation.id)}
                  onSavedToast={
                    isSalle
                      ? t.reservations.sallePdfDownloaded
                      : t.reservations.pdfDownloadedToast
                  }
                  onErrorToast={t.reservations.pdfDownloadError}
                />
                {canCancel && (
                  <button
                    type="button"
                    onClick={() => setCancelOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100"
                  >
                    <XCircle className="h-4 w-4" />
                    <span>
                      {isSalle ? t.reservations.salleCancelConfirm : t.reservations.cancelReservation}
                    </span>
                  </button>
                )}
                {reservation.status === "CANCELLED" && (
                  <button
                    type="button"
                    onClick={() => setDeleteOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-100"
                  >
                    <Trash2 className="h-4 w-4" />
                    <span>{t.reservations.deleteOperation}</span>
                  </button>
                )}
              </div>
            }
          />

          {/* Sale Name Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
              <div className="flex-1 space-y-1.5">
                <div className="flex items-center gap-2">
                  <label className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    {t.reservations.saleNameLabel}
                  </label>
                  <span
                    className={`inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                      reservation.customName
                        ? "bg-indigo-50 text-indigo-700"
                        : "bg-slate-100 text-slate-600"
                    }`}
                  >
                    {reservation.customName
                      ? t.reservations.saleNameCustomBadge
                      : t.reservations.saleNameAutoBadge}
                  </span>
                </div>
                <input
                  type="text"
                  maxLength={180}
                  value={saleNameDraft}
                  onChange={(e) =>
                    setSaleNameEdit({ sourceName: serverSaleName, value: e.target.value })
                  }
                  className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
                <p className="text-xs text-slate-500">
                  {t.reservations.saleNamePdfPreview}{" "}
                  <span className="font-medium text-slate-700">
                    {(saleNameDraft.trim() || reservation.saleName || "venda") + ".pdf"}
                  </span>
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {reservation.customName && (
                  <button
                    type="button"
                    disabled={savingSaleName}
                    onClick={() => void handleUseDefaultSaleName()}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                    <span>{t.reservations.useDefaultName}</span>
                  </button>
                )}
                <button
                  type="button"
                  disabled={
                    savingSaleName ||
                    !saleNameDraft.trim() ||
                    saleNameDraft.trim() === (reservation.saleName ?? "")
                  }
                  onClick={() => void handleSaveSaleName()}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
                >
                  <span>{t.reservations.saveSaleName}</span>
                </button>
              </div>
            </div>
          </div>

          {/* Customer Info Card */}
          <div className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:flex-row sm:items-center">
            <CustomerAvatar
              customerId={reservation.customerId}
              name={reservation.customerName}
              photo={reservation.customerPhoto}
              updatedAt={customer?.updatedAt || reservation.updatedAt}
              size="lg"
            />
            <div className="grid flex-1 grid-cols-1 gap-3 text-sm sm:grid-cols-4">
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.reservations.customer}
                </p>
                <Link
                  href={`/customers/detail?id=${reservation.customerId}`}
                  className="mt-0.5 block font-semibold text-indigo-600 hover:underline"
                >
                  {reservation.customerName}
                </Link>
                <p className="text-xs text-slate-500">
                  {reservation.customerCpf ? formatCpf(reservation.customerCpf) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.customers.whatsapp}
                </p>
                <p className="mt-0.5 font-medium text-slate-800">
                  {customer ? formatPhone(customer.whatsapp) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.customers.address}
                </p>
                <p className="mt-0.5 font-medium text-slate-800">
                  {customer?.address ? formatAddressLine(customer.address) : "—"}
                </p>
              </div>
              <div>
                <p className="text-xs font-semibold uppercase text-slate-400">
                  {t.reservations.status}
                </p>
                <div className="mt-1 flex flex-wrap items-center gap-2">
                  <EnumBadge category="reservationStatus" value={reservation.status} />
                  {isDirectSalle ? (
                    <span className="inline-flex items-center rounded-md bg-violet-50 px-2 py-0.5 text-[11px] font-semibold text-violet-700 ring-1 ring-inset ring-violet-200">
                      {t.reservations.directSalleBadge}
                    </span>
                  ) : isSalle ? (
                    <span className="inline-flex items-center rounded-md bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                      {t.reservations.convertedFromReservationBadge}
                    </span>
                  ) : null}
                  {reservation.expectedDeliveryDate && (
                    <span className="text-xs text-slate-500">
                      {t.reservations.expectedDeliveryDate}:{" "}
                      {formatDate(reservation.expectedDeliveryDate, locale)}
                    </span>
                  )}
                </div>
              </div>
            </div>
          </div>

          {/* KPI Strip */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label={t.reservations.agreedTotal}
              value={formatCurrency(reservation.totalAmount)}
              icon={<CheckCircle2 className="h-5 w-5" />}
              accent="indigo"
            />
            <KpiCard
              label={t.reservations.paidAmount}
              value={formatCurrency(reservation.paidAmount)}
              hint={`${reservation.confirmedPaymentsCount} ${t.reservations.confirmedPayments.toLowerCase()}`}
              icon={<DollarSign className="h-5 w-5" />}
              accent="emerald"
            />
            <KpiCard
              label={t.reservations.outstandingBalance}
              value={formatCurrency(reservation.outstandingBalance)}
              icon={<Wallet className="h-5 w-5" />}
              accent="amber"
            />
            <KpiCard
              label={t.reservations.completionPercentage}
              value={`${completionPct.toFixed(1)}%`}
              icon={<Percent className="h-5 w-5" />}
              accent={completionPct >= 100 ? "emerald" : "indigo"}
            />
          </div>

          {/* Completion Bar & Notes */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-2 flex items-center justify-between text-xs font-semibold text-slate-600">
              <span>{t.reservations.completionPercentage}</span>
              <span className="tabular-nums">
                {formatCurrency(reservation.paidAmount)} / {formatCurrency(reservation.totalAmount)} ({completionPct.toFixed(1)}%)
              </span>
            </div>
            <div className="h-3 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className={`h-full rounded-full transition-all ${
                  completionPct >= 100 ? "bg-emerald-500" : "bg-indigo-600"
                }`}
                style={{ width: `${completionPct}%` }}
              />
            </div>

            {(reservation.notes ||
              isDirectSalle ||
              reservation.confirmedAt ||
              (reservation.salleAt && !isDirectSalle) ||
              reservation.cancelledAt) && (
              <div className="mt-4 flex flex-wrap gap-4 border-t border-slate-100 pt-3 text-xs text-slate-600">
                {isDirectSalle && (
                  <p className="text-violet-700">
                    <strong>{t.reservations.directSalleBadge}:</strong>{" "}
                    {t.reservations.directSalleNoReservationNote}
                  </p>
                )}
                {reservation.notes && (
                  <p>
                    <strong className="text-slate-700">{t.reservations.notes}:</strong> {reservation.notes}
                  </p>
                )}
                {reservation.confirmedAt && (
                  <p>
                    <strong className="text-sky-700">{t.reservations.confirmedAt}:</strong>{" "}
                    {formatDateTime(reservation.confirmedAt, locale)}
                  </p>
                )}
                {reservation.salleAt && !isDirectSalle && (
                  <p>
                    <strong className="text-violet-700">{t.reservations.salleAt}:</strong>{" "}
                    {formatDateTime(reservation.salleAt, locale)}
                  </p>
                )}
                {reservation.cancelledAt && (
                  <p>
                    <strong className="text-rose-700">{t.reservations.cancelledAt}:</strong>{" "}
                    {formatDateTime(reservation.cancelledAt, locale)}
                  </p>
                )}
              </div>
            )}

            {reservation.statusHistory && reservation.statusHistory.length > 0 && (
              <div className="mt-4 border-t border-slate-100 pt-3">
                <h3 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">
                  {t.reservations.statusHistoryTitle}
                </h3>
                <ul className="space-y-1.5 text-xs text-slate-600">
                  {reservation.statusHistory.map((h) => (
                    <li key={h.id} className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-[11px] text-slate-400">
                        {formatDateTime(h.changedAt, locale)}
                      </span>
                      <span className="font-semibold text-slate-800">
                        {h.fromStatus ? `${t.enums.reservationStatus[h.fromStatus]} → ` : ""}
                        {t.enums.reservationStatus[h.toStatus]}
                      </span>
                      {h.changedBy && <span className="text-slate-400">({h.changedBy})</span>}
                      {h.reason && <span className="text-slate-500">— {h.reason}</span>}
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {/* Reserved Items Table */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-bold text-slate-900">
                {isSalle ? t.reservations.salleItemsTitle : t.reservations.itemsTitle} (
                {reservation.items.length})
              </h2>
              <p className="text-xs text-slate-500">{t.reservations.referencePriceHint}</p>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[640px] text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="py-2.5 pr-3">{t.reservations.product}</th>
                    <th className="px-3 py-2.5 text-right">{t.reservations.quantity}</th>
                    <th className="px-3 py-2.5 text-right">{t.reservations.referenceUnitPrice}</th>
                    <th className="px-3 py-2.5 text-right">{t.reservations.finalUnitPrice}</th>
                    <th className="py-2.5 pl-3 text-right">{t.reservations.itemFinalSubtotal}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {reservation.items.map((item) => {
                    const effectiveFinalUnit = Number(item.finalUnitPrice ?? item.unitPrice);
                    return (
                      <tr key={item.id}>
                        <td className="py-3 pr-3 font-medium text-slate-900">{item.productName}</td>
                        <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                          {item.quantity}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-slate-400">
                          {formatCurrency(item.unitPrice)}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                          {formatCurrency(effectiveFinalUnit)}
                        </td>
                        <td className="tabular-nums py-3 pl-3 text-right font-semibold text-slate-900">
                          {formatCurrency(effectiveFinalUnit * item.quantity)}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
                <tfoot className="border-t border-slate-200 bg-slate-50/70">
                  <tr>
                    <td
                      colSpan={4}
                      className="px-3 py-2.5 text-right text-xs font-bold uppercase tracking-wider text-slate-600"
                    >
                      {t.reservations.itemsFinalTotalSum}
                    </td>
                    <td className="tabular-nums py-2.5 pl-3 pr-0 text-right text-sm font-bold text-slate-900">
                      {formatCurrency(
                        reservation.items.reduce(
                          (acc, item) =>
                            acc + Number(item.finalUnitPrice ?? item.unitPrice) * item.quantity,
                          0
                        )
                      )}
                    </td>
                  </tr>
                </tfoot>
              </table>
            </div>
          </section>

          {/* Reservation Installments */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-base font-bold text-slate-900">
                  {t.reservations.installmentsTitle} ({(reservation.installments || []).length})
                </h2>
                {reservation.installments && reservation.installments.length > 0 && (
                  <span
                    className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                      reservation.installmentConfigurationMode === "CUSTOM"
                        ? "bg-amber-50 text-amber-800 ring-1 ring-inset ring-amber-200"
                        : "bg-indigo-50 text-indigo-700 ring-1 ring-inset ring-indigo-200"
                    }`}
                  >
                    {reservation.installmentConfigurationMode === "CUSTOM"
                      ? t.reservations.modeCustom
                      : t.reservations.modeEqual}
                  </span>
                )}
              </div>
              {reservation.status !== "CANCELLED" && (
                <div className="no-print flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={openScheduleModal}
                    disabled={Number(reservation.outstandingBalance) <= 0}
                    title={
                      Number(reservation.outstandingBalance) <= 0
                        ? t.reservations.reconfigNoOutstandingBalance
                        : undefined
                    }
                    className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    <SlidersHorizontal className="h-3.5 w-3.5" />
                    <span>{t.reservations.configureSchedule}</span>
                  </button>
                  <button
                    type="button"
                    onClick={openAddInstallmentModal}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    <span>{t.reservations.addInstallment}</span>
                  </button>
                </div>
              )}
            </div>

            {!reservation.installments || reservation.installments.length === 0 ? (
              <p className="py-6 text-center text-sm text-slate-500">
                {t.reservations.noInstallmentsYet}
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[760px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.installments.installmentNumber}</th>
                      <th className="px-3 py-2.5">{t.installments.dueDate}</th>
                      <th className="px-3 py-2.5">{t.reservations.configurationModeColumn}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.originalAmount}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.paidAmount}</th>
                      <th className="px-3 py-2.5 text-right">{t.installments.outstandingBalance}</th>
                      <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {reservation.installments.map((inst) => (
                      <tr key={inst.id} className="hover:bg-slate-50/70">
                        <td className="py-3 pr-3">
                          <span className="font-semibold text-slate-900">
                            {formatInstLabel(inst)}
                          </span>
                          {inst.description && (
                            <p className="mt-0.5 text-xs text-slate-500">{inst.description}</p>
                          )}
                        </td>
                        <td className="px-3 py-3 text-slate-600">
                          {inst.dueDate ? formatDate(inst.dueDate, locale) : "—"}
                        </td>
                        <td className="px-3 py-3">
                          {inst.manualAmount ? (
                            <span className="inline-flex items-center gap-1 rounded-md bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                              <Lock className="h-3 w-3" />
                              <span>{t.reservations.manualIndicator}</span>
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 rounded-md bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">
                              <Sparkles className="h-3 w-3" />
                              <span>{t.reservations.autoIndicator}</span>
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="installmentStatus" value={inst.status} />
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-slate-700">
                          <div>{formatCurrency(inst.amount)}</div>
                          {inst.originalAmount != null &&
                            Math.abs(Number(inst.originalAmount) - Number(inst.amount)) > 0.001 && (
                              <div className="text-[11px] text-slate-400">
                                {t.reservations.reconfigOriginalAmountLabel}:{" "}
                                {formatCurrency(inst.originalAmount)}
                              </div>
                            )}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right text-emerald-700">
                          {formatCurrency(inst.paidAmount)}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                          {formatCurrency(inst.outstandingBalance)}
                        </td>
                        <td className="no-print py-3 pl-3 text-right">
                          {reservation.status !== "CANCELLED" &&
                            Number(inst.outstandingBalance) > 0 && (
                              <button
                                type="button"
                                onClick={() => openPaymentModal(inst)}
                                className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                              >
                                <CreditCard className="h-3.5 w-3.5" />
                                <span>{t.reservations.payInstallment}</span>
                              </button>
                            )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Flexible Partial Payments History */}
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-bold text-slate-900">
                {t.reservations.paymentHistory} ({reservation.payments.length})
              </h2>
              {canPay && (
                <button
                  type="button"
                  onClick={() => openPaymentModal()}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                >
                  <CreditCard className="h-3.5 w-3.5" />
                  <span>{t.reservations.registerPayment}</span>
                </button>
              )}
            </div>

            {reservation.payments.length === 0 ? (
              <p className="py-8 text-center text-sm text-slate-500">{t.reservations.noPayments}</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[780px] text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-2.5 pr-3">{t.payments.paymentSequence}</th>
                      <th className="px-3 py-2.5">{t.payments.installmentColumn}</th>
                      <th className="px-3 py-2.5">{t.reservations.paymentDate}</th>
                      <th className="px-3 py-2.5">{t.reservations.paymentMethod}</th>
                      <th className="px-3 py-2.5">{t.common.status}</th>
                      <th className="px-3 py-2.5">{t.reservations.transactionReference}</th>
                      <th className="px-3 py-2.5">{t.reservations.notes}</th>
                      <th className="px-3 py-2.5 text-right">{t.common.amount}</th>
                      <th className="no-print py-2.5 pl-3 text-right">{t.common.actions}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {reservation.payments.map((payment) => (
                      <tr key={payment.id} className="hover:bg-slate-50/70">
                        <td className="tabular-nums py-3 pr-3 font-semibold text-indigo-700">
                          {payment.paymentNumber != null ? formatPayLabel(payment) : "—"}
                        </td>
                        <td className="px-3 py-3 font-medium text-slate-800">
                          {payment.installmentNumber != null ? (
                            formatInstLabel(payment)
                          ) : payment.downPayment ? (
                            <span className="inline-flex items-center rounded-md bg-emerald-100 px-2 py-0.5 text-xs font-semibold text-emerald-800">
                              {t.reservations.downPaymentBadge}
                            </span>
                          ) : (
                            t.reservations.unassignedPayment
                          )}
                        </td>
                        <td className="px-3 py-3 text-slate-700">
                          {formatDateTime(payment.paymentDate, locale)}
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="paymentMethod" value={payment.paymentMethod} />
                        </td>
                        <td className="px-3 py-3">
                          <EnumBadge category="paymentStatus" value={payment.status} />
                        </td>
                        <td className="px-3 py-3 text-slate-500">
                          {payment.transactionReference || "—"}
                        </td>
                        <td className="px-3 py-3 text-xs text-slate-500">
                          {payment.notes || "—"}
                        </td>
                        <td className="tabular-nums px-3 py-3 text-right font-semibold text-slate-900">
                          {formatCurrency(payment.amount)}
                        </td>
                        <td className="no-print py-3 pl-3 text-right">
                          {reservation.status !== "CANCELLED" && (
                              <div className="inline-flex items-center gap-1">
                                {payment.status === "CONFIRMED" && (
                                  <button
                                    type="button"
                                    onClick={() => openCorrectPaymentModal(payment)}
                                    title={t.reservations.correctPayment}
                                    className="rounded-lg p-1.5 text-slate-500 hover:bg-indigo-50 hover:text-indigo-600"
                                  >
                                    <Edit3 className="h-4 w-4" />
                                  </button>
                                )}
                                <button
                                  type="button"
                                  onClick={() => setDeletePaymentTarget(payment)}
                                  title={t.reservations.deletePayment}
                                  className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                                >
                                  <Trash2 className="h-4 w-4" />
                                </button>
                                {payment.status === "CONFIRMED" && (
                                  <button
                                    type="button"
                                    onClick={() => setRefundPaymentTarget(payment)}
                                    title={t.reservations.refundPayment}
                                    className="rounded-lg p-1.5 text-slate-500 hover:bg-amber-50 hover:text-amber-600"
                                  >
                                    <RotateCcw className="h-4 w-4" />
                                  </button>
                                )}
                              </div>
                            )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      ) : null}

      {/* Register Payment Modal */}
      <RegisterPaymentModal
        target={payModalTarget}
        onClose={() => setPayModalTarget(null)}
        onSuccess={loadReservation}
      />

      {/* Add Installment Modal */}
      <Modal
        open={addInstOpen}
        onClose={() => setAddInstOpen(false)}
        title={t.reservations.addInstallmentTitle}
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => setAddInstOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="add-reservation-installment-form"
              disabled={addInstSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {addInstSubmitting ? t.common.saving : t.reservations.addInstallment}
            </button>
          </>
        }
      >
        <form
          id="add-reservation-installment-form"
          onSubmit={(e) => void handleAddInstallment(e)}
          className="space-y-4"
        >
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.installmentAmount} *
            </label>
            <CurrencyInput
              valueCents={addInstAmountCents}
              onChangeCents={setAddInstAmountCents}
              required
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.installmentDueDateOptional}
            </label>
            <input
              type="date"
              value={addInstDueDate}
              onChange={(e) => setAddInstDueDate(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.installmentDescriptionColumn} ({t.common.optional})
            </label>
            <input
              type="text"
              maxLength={180}
              value={addInstDescription}
              onChange={(e) => setAddInstDescription(e.target.value)}
              placeholder={t.reservations.installmentDescriptionPlaceholder}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      {/* Configure Flexible Installment Schedule Modal */}
      <Modal
        open={scheduleOpen}
        onClose={() => !schedSubmitting && setScheduleOpen(false)}
        title={t.reservations.configureScheduleTitle}
        subtitle={t.reservations.configureScheduleSubtitle}
        size="lg"
        footer={
          <>
            <button
              type="button"
              onClick={() => setScheduleOpen(false)}
              disabled={schedSubmitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="configure-installment-schedule-form"
              disabled={schedSubmitting || !scheduleModalPreview.valid}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {schedSubmitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form
          id="configure-installment-schedule-form"
          onSubmit={(e) => void handleSaveSchedule(e)}
          className="space-y-4"
        >
          {!existingDownPayment && reservation && Number(reservation.outstandingBalance) > 0 && (
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3.5 space-y-3">
              <p className="text-xs font-bold uppercase tracking-wider text-slate-700">
                {t.reservations.reconfigOptionalDownPaymentTitle}
              </p>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div>
                  <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                    {t.reservations.downPaymentAmount}
                  </label>
                  <CurrencyInput
                    valueCents={schedDpCents}
                    onChangeCents={setSchedDpCents}
                    placeholder="R$ 0,00"
                    className={`w-full rounded-xl border bg-white px-3 py-2 text-sm font-semibold text-slate-900 outline-none ${
                      scheduleModalPreview.downPaymentError
                        ? "border-rose-400 focus:border-rose-600"
                        : "border-slate-300 focus:border-indigo-500"
                    }`}
                  />
                </div>
                <div>
                  <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                    {t.reservations.downPaymentDate}
                  </label>
                  <input
                    type="date"
                    value={schedDpDate}
                    onChange={(e) => setSchedDpDate(e.target.value)}
                    className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                    {t.reservations.downPaymentMethod}
                  </label>
                  <select
                    value={schedDpMethod}
                    onChange={(e) => setSchedDpMethod(e.target.value as PaymentMethod)}
                    className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 outline-none focus:border-indigo-500"
                  >
                    {PAYMENT_METHODS.map((pm) => (
                      <option key={pm} value={pm}>
                        {t.enums.paymentMethod[pm]}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
              {scheduleModalPreview.downPaymentError === "EXCEEDS_REMAINING_BALANCE" && (
                <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
                  {t.reservations.downPaymentExceedsRemainingError}
                </p>
              )}
              {scheduleModalPreview.downPaymentError === "NEGATIVE_DOWN_PAYMENT" && (
                <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-800">
                  {t.reservations.downPaymentNegativeError}
                </p>
              )}
            </div>
          )}

          {scheduleModalPreview.isFullyPaidWithDownPayment ? (
            <div className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3.5 py-3 text-xs font-medium text-emerald-900">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
              <span>{t.reservations.reconfigDownPaymentFullyPaidNotice}</span>
            </div>
          ) : (
            <InstallmentScheduleConfigurator
              totalAmount={scheduleModalPreview.effectiveRemainingBalance}
              isReconfiguration
              totalSaleAmount={reservation ? Number(reservation.totalAmount) : 0}
              totalRecordedPayments={
                reservation
                  ? Number(reservation.paidAmount ?? 0) +
                    scheduleModalPreview.additionalDownPaymentAmount
                  : 0
              }
              preservedInstallments={schedPreserved}
              recordedDownPaymentAmount={
                existingDownPayment
                  ? Number(existingDownPayment.amount)
                  : scheduleModalPreview.additionalDownPaymentAmount
              }
              finalInstallmentRounding
              mode={schedMode}
              onModeChange={setSchedMode}
              installmentCount={schedCount}
              onInstallmentCountChange={setSchedCount}
              firstDueDate={schedFirstDueDate}
              onFirstDueDateChange={setSchedFirstDueDate}
              paymentDay={schedPaymentDay}
              onPaymentDayChange={setSchedPaymentDay}
              drafts={schedDrafts}
              onDraftsChange={setSchedDrafts}
              calculation={scheduleModalCalc}
            />
          )}
        </form>
      </Modal>

      {/* Edit Reservation Modal */}
      <Modal
        open={editOpen}
        onClose={() => setEditOpen(false)}
        title={isSalle ? t.reservations.salleEditTitle : t.reservations.editReservation}
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setEditOpen(false)}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="edit-reservation-form"
              disabled={editSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {editSubmitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="edit-reservation-form" onSubmit={(e) => void handleEditSave(e)} className="space-y-4">
          {reservation && Number(reservation.paidAmount ?? 0) > 0 && (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50/70 p-3 text-xs space-y-1.5 text-emerald-900">
              <p className="font-medium">{t.reservations.editPreservedPaymentsNotice}</p>
              <div className="flex flex-wrap gap-4 pt-1">
                <span>
                  {t.reservations.reconfigPreservedPaidTotal}:{" "}
                  <strong className="tabular-nums">
                    {formatCurrency(reservation.paidAmount)}
                  </strong>
                </span>
                {existingDownPayment && (
                  <span>
                    {t.reservations.downPaymentRecordedLabel}:{" "}
                    <strong className="tabular-nums">
                      {formatCurrency(existingDownPayment.amount)}
                    </strong>
                  </span>
                )}
                <span>
                  {t.reservations.remainingBalanceLabel}:{" "}
                  <strong className="tabular-nums">
                    {formatCurrency(reservation.outstandingBalance)}
                  </strong>
                </span>
              </div>
            </div>
          )}
          {reservation && reservation.items.length > 0 && (
            <div className="space-y-2.5">
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {isSalle ? t.reservations.salleItemsTitle : t.reservations.itemsTitle}
              </label>
              {reservation.items.map((item) => {
                const itemCents = editItemPrices[item.id] ?? null;
                return (
                  <div
                    key={item.id}
                    className="grid grid-cols-1 gap-2 rounded-xl border border-slate-200 bg-slate-50/60 p-3 sm:grid-cols-12 sm:items-center"
                  >
                    <div className="sm:col-span-5">
                      <p className="text-sm font-semibold text-slate-900">{item.productName}</p>
                      <p className="text-[11px] text-slate-500">
                        {t.reservations.quantity}: {item.quantity} ·{" "}
                        {t.reservations.referenceUnitPrice}: {formatCurrency(item.unitPrice)}
                      </p>
                    </div>
                    <div className="sm:col-span-4">
                      <CurrencyInput
                        valueCents={itemCents}
                        onChangeCents={(cents) =>
                          setEditItemPrices((prev) => ({ ...prev, [item.id]: cents }))
                        }
                        required
                        aria-label={t.reservations.finalUnitPrice}
                        className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
                      />
                    </div>
                    <div className="text-right text-xs font-bold text-slate-900 tabular-nums sm:col-span-3">
                      {itemCents !== null ? formatBrlFromCents(itemCents * item.quantity) : "—"}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.agreedTotal}
            </label>
            <div className="flex h-[42px] w-full items-center rounded-xl border border-slate-200 bg-slate-100 px-3.5 py-2.5 text-sm font-bold text-slate-900 tabular-nums">
              {formatBrlFromCents(editComputedTotalCents)}
            </div>
            <p className="mt-1 text-[11px] text-slate-500">{t.reservations.referencePriceHint}</p>
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.expectedDeliveryDate} ({t.common.optional})
            </label>
            <input
              type="date"
              value={editExpectedDate}
              onChange={(e) => setEditExpectedDate(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.notes} ({t.common.optional})
            </label>
            <textarea
              rows={3}
              value={editNotes}
              onChange={(e) => setEditNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      {/* Refund Payment Modal */}
      <Modal
        open={refundPaymentTarget !== null}
        onClose={() => {
          setRefundPaymentTarget(null);
          setPaymentActionReason("");
        }}
        title={t.reservations.refundPayment}
        size="sm"
        footer={
          <>
            <button
              type="button"
              onClick={() => {
                setRefundPaymentTarget(null);
                setPaymentActionReason("");
              }}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="payment-action-form"
              disabled={paymentActionLoading}
              className="rounded-lg bg-amber-600 px-4 py-2 text-sm font-semibold text-white hover:bg-amber-700 disabled:opacity-50"
            >
              {paymentActionLoading ? t.common.saving : t.common.confirm}
            </button>
          </>
        }
      >
        <form
          id="payment-action-form"
          onSubmit={(e) => void handleRefundPayment(e)}
          className="space-y-3"
        >
          {refundPaymentTarget && (
            <p className="text-sm text-slate-600">
              {formatCurrency(refundPaymentTarget.amount)} ·{" "}
              {t.enums.paymentMethod[refundPaymentTarget.paymentMethod]}
            </p>
          )}
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.paymentActionReason}
            </label>
            <textarea
              rows={2}
              value={paymentActionReason}
              onChange={(e) => setPaymentActionReason(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      {/* Correct Reservation Payment Modal */}
      <Modal
        open={Boolean(correctPaymentTarget)}
        onClose={() => !corrSubmitting && setCorrectPaymentTarget(null)}
        title={t.reservations.correctPaymentTitle}
        subtitle={
          correctPaymentTarget && reservation
            ? `${formatPayLabel(correctPaymentTarget)} · ${t.reservations.correctPaymentSubtitle}`
            : t.reservations.correctPaymentSubtitle
        }
        size="md"
        footer={
          <>
            <button
              type="button"
              onClick={() => setCorrectPaymentTarget(null)}
              disabled={corrSubmitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              {t.common.cancel}
            </button>
            <button
              type="submit"
              form="correct-reservation-payment-form"
              disabled={corrSubmitting}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {corrSubmitting ? t.common.saving : t.reservations.deleteAndReregister}
            </button>
          </>
        }
      >
        <form
          id="correct-reservation-payment-form"
          onSubmit={(e) => void handleCorrectPayment(e)}
          className="space-y-4"
        >
          {reservation?.installments && reservation.installments.length > 0 && (
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.targetInstallment}
              </label>
              <select
                value={corrInstallmentId}
                onChange={(e) => setCorrInstallmentId(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                <option value="">{t.reservations.unassignedPayment}</option>
                {reservation.installments.map((inst) => (
                  <option key={inst.id} value={inst.id}>
                    {formatInstLabel(inst)} ({formatCurrency(inst.amount)})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentAmount} *
              </label>
              <CurrencyInput
                valueCents={corrAmountCents}
                onChangeCents={setCorrAmountCents}
                required
                className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentMethod} *
              </label>
              <select
                value={corrMethod}
                onChange={(e) => setCorrMethod(e.target.value as PaymentMethod)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              >
                {PAYMENT_METHODS.map((pm) => (
                  <option key={pm} value={pm}>
                    {t.enums.paymentMethod[pm]}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.paymentDate}
              </label>
              <input
                type="datetime-local"
                value={corrDate}
                onChange={(e) => setCorrDate(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
                {t.reservations.transactionReference} ({t.common.optional})
              </label>
              <input
                type="text"
                maxLength={150}
                value={corrReference}
                onChange={(e) => setCorrReference(e.target.value)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
              />
            </div>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-600">
              {t.reservations.paymentNotes} ({t.common.optional})
            </label>
            <textarea
              rows={2}
              value={corrNotes}
              onChange={(e) => setCorrNotes(e.target.value)}
              className="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 outline-none focus:border-indigo-500"
            />
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={deletePaymentTarget !== null}
        onClose={() => !paymentActionLoading && setDeletePaymentTarget(null)}
        onConfirm={handleDeletePayment}
        title={t.reservations.deletePaymentTitle}
        message={t.reservations.deletePaymentMessage}
        confirmLabel={t.reservations.deletePayment}
        variant="danger"
        loading={paymentActionLoading}
      />

      <ConfirmDialog
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        onConfirm={handleCancelReservation}
        title={isSalle ? t.reservations.salleCancelTitle : t.reservations.cancelTitle}
        message={t.reservations.cancelMessage}
        confirmLabel={
          isSalle ? t.reservations.salleCancelConfirm : t.reservations.cancelReservation
        }
        variant="danger"
        loading={lifecycleLoading}
      />

      <ConfirmDialog
        open={deleteOpen}
        onClose={() => setDeleteOpen(false)}
        onConfirm={handleDeleteCancelled}
        title={t.reservations.deleteTitle}
        message={t.reservations.deleteMessage}
        confirmLabel={t.reservations.deleteOperation}
        variant="danger"
        loading={deleting}
      />
    </AppShell>
  );
}

export default function ReservationDetailPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={6} />}>
      <ReservationDetailContent />
    </Suspense>
  );
}
