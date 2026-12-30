"use client";

import React, { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams, type ReadonlyURLSearchParams } from "next/navigation";
import {
  Ban,
  Edit2,
  History,
  Plus,
  Search,
  Trash2,
  UserPlus,
  Users,
} from "lucide-react";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/ui/PageHeader";
import { EmptyState } from "@/components/ui/EmptyState";
import { LoadingSkeleton } from "@/components/ui/LoadingSkeleton";
import { Modal } from "@/components/ui/Modal";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { AddressFields } from "@/components/ui/AddressFields";
import { CustomerAvatar, invalidateCustomerAvatarCache } from "@/components/ui/CustomerAvatar";
import { ProfilePhotoUpload } from "@/components/ui/ProfilePhotoUpload";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { CustomerWhatsAppButton } from "@/components/whatsapp/CustomerWhatsAppButton";
import { customersApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import {
  cleanAddressDto,
  formatAddressLine,
  formatCnpj,
  formatCpf,
  formatDate,
  formatPhone,
  formatTaxId,
} from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { AddressDto, CustomerResponse, CustomerType } from "@/types/api";

const EMPTY_ADDRESS: AddressDto = {
  postalCode: "",
  street: "",
  number: "",
  complement: "",
  neighborhood: "",
  city: "",
  state: "",
};

function CustomersContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { locale, t } = useLocale();
  const toast = useToast();

  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [search, setSearch] = useState("");
  const [showInactive, setShowInactive] = useState(false);
  const [loading, setLoading] = useState(true);

  const [modalOpen, setModalOpen] = useState(false);
  const [dismissedParams, setDismissedParams] = useState<ReadonlyURLSearchParams | null>(null);
  const [editing, setEditing] = useState<CustomerResponse | null>(null);
  const [customerType, setCustomerType] = useState<CustomerType>("INDIVIDUAL");
  const [cpf, setCpf] = useState("");
  const [name, setName] = useState("");
  const [whatsapp, setWhatsapp] = useState("");
  const [selectedPhotoFile, setSelectedPhotoFile] = useState<File | null>(null);
  const [removeExistingPhoto, setRemoveExistingPhoto] = useState(false);
  const [photoUploadProgress, setPhotoUploadProgress] = useState<number | null>(null);
  const [address, setAddress] = useState<AddressDto>(EMPTY_ADDRESS);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const [deleteTarget, setDeleteTarget] = useState<CustomerResponse | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState<CustomerResponse | null>(null);
  const [deactivating, setDeactivating] = useState(false);

  const fetchCustomers = useCallback(
    async (query: string, includeInactive: boolean) => {
      setLoading(true);
      try {
        const res = await customersApi.list(query.trim() || undefined, includeInactive);
        setCustomers(res);
      } catch (err) {
        toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
      } finally {
        setLoading(false);
      }
    },
    [toast, t.common.unexpectedError]
  );

  useEffect(() => {
    const timer = setTimeout(() => {
      void fetchCustomers(search, showInactive);
    }, 250);
    return () => clearTimeout(timer);
  }, [fetchCustomers, search, showInactive]);

  const isUrlCreateOpen =
    searchParams.get("action") === "new" && dismissedParams !== searchParams;
  const isModalOpen = modalOpen || isUrlCreateOpen;

  const resetFormFields = () => {
    setEditing(null);
    setCustomerType("INDIVIDUAL");
    setCpf("");
    setName("");
    setWhatsapp("");
    setSelectedPhotoFile(null);
    setRemoveExistingPhoto(false);
    setPhotoUploadProgress(null);
    setAddress(EMPTY_ADDRESS);
    setFieldErrors({});
  };

  const openCreateModal = () => {
    resetFormFields();
    setModalOpen(true);
  };

  const openEditModal = (c: CustomerResponse) => {
    const doc = c.documentNumber || c.cpf;
    const digits = doc.replace(/\D/g, "");
    const resolvedType: CustomerType =
      c.customerType ?? (digits.length === 14 ? "COMPANY" : "INDIVIDUAL");
    setEditing(c);
    setCustomerType(resolvedType);
    setCpf(resolvedType === "COMPANY" ? formatCnpj(digits) : formatCpf(digits));
    setName(c.name);
    setWhatsapp(c.whatsapp || "");
    setSelectedPhotoFile(null);
    setRemoveExistingPhoto(false);
    setPhotoUploadProgress(null);
    setAddress(c.address || EMPTY_ADDRESS);
    setFieldErrors({});
    setModalOpen(true);
  };

  const closeModal = () => {
    setModalOpen(false);
    setDismissedParams(searchParams);
    resetFormFields();
    if (searchParams.get("action") === "new") {
      router.replace("/customers");
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setFieldErrors({});
    const normalizedDoc = cpf.replace(/\D/g, "");
    const payload = {
      cpf: normalizedDoc,
      customerType,
      documentNumber: normalizedDoc,
      name: name.trim(),
      whatsapp: whatsapp.trim() || null,
      photo: editing && !removeExistingPhoto ? editing.photo : null,
      address: cleanAddressDto(address),
    };
    try {
      let savedCustomer: CustomerResponse;
      if (editing) {
        savedCustomer = await customersApi.update(editing.id, payload);
      } else {
        savedCustomer = await customersApi.create(payload);
      }

      if (selectedPhotoFile) {
        try {
          setPhotoUploadProgress(0);
          await customersApi.uploadPhoto(
            savedCustomer.id,
            selectedPhotoFile,
            setPhotoUploadProgress
          );
          invalidateCustomerAvatarCache(savedCustomer.id);
        } catch (uploadErr) {
          toast.error(
            uploadErr instanceof ApiError
              ? `${t.customers.photoUploadFailed} (${uploadErr.message})`
              : t.customers.photoUploadFailed
          );
          closeModal();
          await fetchCustomers(search, showInactive);
          return;
        }
      } else if (editing && removeExistingPhoto && editing.photo) {
        await customersApi.deletePhoto(savedCustomer.id);
        invalidateCustomerAvatarCache(savedCustomer.id);
      }

      toast.success(editing ? t.customers.updatedToast : t.customers.createdToast);
      closeModal();
      await fetchCustomers(search, showInactive);
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
      setPhotoUploadProgress(null);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await customersApi.delete(deleteTarget.id);
      toast.success(t.customers.deletedToast);
      setDeleteTarget(null);
      await fetchCustomers(search, showInactive);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeleting(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivating(true);
    try {
      await customersApi.deactivate(deactivateTarget.id);
      toast.success(t.common.deactivatedToast);
      setDeactivateTarget(null);
      await fetchCustomers(search, showInactive);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : t.common.unexpectedError);
    } finally {
      setDeactivating(false);
    }
  };

  return (
    <AppShell requiredRole="COMPANY_ACCOUNT">
      <PageHeader
        title={t.customers.title}
        subtitle={t.customers.subtitle}
        actions={
          <button
            type="button"
            onClick={openCreateModal}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" />
            <span>{t.customers.newCustomer}</span>
          </button>
        }
      />

      {/* Search Bar */}
      <div className="mb-5 flex flex-wrap items-center gap-4">
        <div className="relative w-full max-w-md flex-1">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder={t.customers.searchPlaceholder}
            className={`${inputClassName} pl-10`}
          />
        </div>
        <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-slate-600">
          <input
            type="checkbox"
            checked={showInactive}
            onChange={(e) => setShowInactive(e.target.checked)}
            className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
          />
          <span>{t.common.showInactive}</span>
        </label>
      </div>

      {loading ? (
        <LoadingSkeleton rows={5} />
      ) : customers.length === 0 ? (
        <EmptyState
          title={t.common.noData}
          icon={<Users className="h-6 w-6" />}
          action={
            <button
              type="button"
              onClick={openCreateModal}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              <UserPlus className="h-4 w-4" />
              <span>{t.customers.newCustomer}</span>
            </button>
          }
        />
      ) : (
        <>
          {/* Desktop Table */}
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50/70 text-xs uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">{t.customers.name}</th>
                    <th className="px-4 py-3.5">{t.customers.documentNumber}</th>
                    <th className="px-4 py-3.5">{t.customers.whatsapp}</th>
                    <th className="px-4 py-3.5">{t.customers.address}</th>
                    <th className="px-4 py-3.5">{t.common.createdAt}</th>
                    <th className="px-5 py-3.5 text-right">{t.common.actions}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {customers.map((c) => {
                    const isInactive = c.active === false;
                    return (
                    <tr key={c.id} className={`hover:bg-slate-50/70 ${isInactive ? "opacity-70" : ""}`}>
                      <td className="px-5 py-3.5">
                        <Link
                          href={`/customers/detail?id=${c.id}`}
                          className="flex items-center gap-3 font-semibold text-slate-900 hover:text-indigo-600"
                        >
                          <CustomerAvatar
                            customerId={c.id}
                            name={c.name}
                            photo={c.photo}
                            updatedAt={c.updatedAt}
                            size="sm"
                          />
                          <span>{c.name}</span>
                          {isInactive && <StatusBadge label={t.common.inactiveBadge} tone="neutral" />}
                        </Link>
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-slate-600">
                        {formatTaxId(c.documentNumber || c.cpf)}
                      </td>
                      <td className="tabular-nums px-4 py-3.5 text-slate-600">
                        {formatPhone(c.whatsapp)}
                      </td>
                      <td className="max-w-xs truncate px-4 py-3.5 text-slate-500">
                        {formatAddressLine(c.address)}
                      </td>
                      <td className="px-4 py-3.5 text-slate-500">
                        {formatDate(c.createdAt, locale)}
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center justify-end gap-1.5">
                          {!isInactive && (
                            <CustomerWhatsAppButton
                              customerPhone={c.whatsapp}
                              customerName={c.name}
                              compact
                            />
                          )}
                          <Link
                            href={`/customers/detail?id=${c.id}`}
                            title={t.customers.financialHistory}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            <History className="h-3.5 w-3.5" />
                            <span>{t.customers.financialHistory}</span>
                          </Link>
                          {!isInactive && (
                            <>
                              <button
                                type="button"
                                onClick={() => openEditModal(c)}
                                title={t.common.edit}
                                className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-900"
                              >
                                <Edit2 className="h-4 w-4" />
                              </button>
                              {c.hasHistoricalRecords ? (
                                <button
                                  type="button"
                                  onClick={() => setDeactivateTarget(c)}
                                  title={t.common.cannotDeleteMessage}
                                  className="rounded-lg p-1.5 text-amber-600 hover:bg-amber-50 hover:text-amber-700"
                                >
                                  <Ban className="h-4 w-4" />
                                </button>
                              ) : (
                                <button
                                  type="button"
                                  onClick={() => setDeleteTarget(c)}
                                  title={t.common.delete}
                                  className="rounded-lg p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600"
                                >
                                  <Trash2 className="h-4 w-4" />
                                </button>
                              )}
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          {/* Mobile Card List */}
          <div className="space-y-3 md:hidden">
            {customers.map((c) => {
              const isInactive = c.active === false;
              return (
              <div
                key={c.id}
                className={`rounded-2xl border border-slate-200 bg-white p-4 shadow-xs ${isInactive ? "opacity-70" : ""}`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-3">
                    <CustomerAvatar
                      customerId={c.id}
                      name={c.name}
                      photo={c.photo}
                      updatedAt={c.updatedAt}
                      size="md"
                    />
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <Link
                          href={`/customers/detail?id=${c.id}`}
                          className="text-base font-semibold text-slate-900 hover:text-indigo-600"
                        >
                          {c.name}
                        </Link>
                        {isInactive && <StatusBadge label={t.common.inactiveBadge} tone="neutral" />}
                      </div>
                      <p className="tabular-nums text-xs text-slate-500">
                        {c.customerType === "COMPANY" ||
                        (c.documentNumber || c.cpf).replace(/\D/g, "").length === 14
                          ? t.customers.cnpj
                          : t.customers.cpf}
                        : {formatTaxId(c.documentNumber || c.cpf)}
                      </p>
                    </div>
                  </div>
                  {!isInactive && (
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => openEditModal(c)}
                        className="rounded-lg p-2 text-slate-500 hover:bg-slate-100"
                      >
                        <Edit2 className="h-4 w-4" />
                      </button>
                      {c.hasHistoricalRecords ? (
                        <button
                          type="button"
                          onClick={() => setDeactivateTarget(c)}
                          title={t.common.cannotDeleteMessage}
                          className="rounded-lg p-2 text-amber-600 hover:bg-amber-50"
                        >
                          <Ban className="h-4 w-4" />
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setDeleteTarget(c)}
                          className="rounded-lg p-2 text-rose-500 hover:bg-rose-50"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                  )}
                </div>
                <div className="mt-2.5 space-y-1 text-xs text-slate-600">
                  <p>WhatsApp: {formatPhone(c.whatsapp)}</p>
                  <p className="line-clamp-2 text-slate-500">
                    {formatAddressLine(c.address)}
                  </p>
                </div>
                <div className="mt-3 flex flex-wrap justify-end gap-2">
                  {!isInactive && (
                    <CustomerWhatsAppButton
                      customerPhone={c.whatsapp}
                      customerName={c.name}
                      compact
                    />
                  )}
                  <Link
                    href={`/customers/detail?id=${c.id}`}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700"
                  >
                    <History className="h-3.5 w-3.5" />
                    <span>{t.customers.financialHistory}</span>
                  </Link>
                </div>
              </div>
              );
            })}
          </div>
        </>
      )}

      {/* Create / Edit Modal */}
      <Modal
        open={isModalOpen}
        onClose={closeModal}
        title={editing ? t.customers.editCustomer : t.customers.newCustomer}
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
              form="customer-form"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {submitting ? t.common.saving : t.common.save}
            </button>
          </>
        }
      >
        <form id="customer-form" onSubmit={handleSave} className="space-y-4">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label={t.customers.customerType} required>
              <select
                value={customerType}
                onChange={(e) => {
                  const nextType = e.target.value as CustomerType;
                  setCustomerType(nextType);
                  setCpf("");
                }}
                className={inputClassName}
              >
                <option value="INDIVIDUAL">{t.customers.individual}</option>
                <option value="COMPANY">{t.customers.company}</option>
              </select>
            </FormField>
            <FormField
              label={customerType === "COMPANY" ? t.customers.cnpj : t.customers.cpf}
              error={fieldErrors.documentNumber || fieldErrors.cpf}
              required
            >
              <input
                type="text"
                required
                maxLength={customerType === "COMPANY" ? 18 : 14}
                placeholder={
                  customerType === "COMPANY" ? "00.000.000/0000-00" : "000.000.000-00"
                }
                value={cpf}
                onChange={(e) => {
                  const digits = e.target.value.replace(/\D/g, "");
                  if (customerType === "COMPANY") {
                    setCpf(formatCnpj(digits.slice(0, 14)));
                  } else {
                    setCpf(formatCpf(digits.slice(0, 11)));
                  }
                }}
                className={`${inputClassName} tabular-nums`}
              />
            </FormField>
          </div>

          <FormField label={t.customers.name} error={fieldErrors.name} required>
            <input
              type="text"
              required
              maxLength={150}
              value={name}
              onChange={(e) => setName(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <ProfilePhotoUpload
            customerId={editing?.id}
            customerName={name}
            existingPhoto={editing?.photo}
            existingUpdatedAt={editing?.updatedAt}
            selectedFile={selectedPhotoFile}
            removeExisting={removeExistingPhoto}
            onSelectFile={(file) => {
              setSelectedPhotoFile(file);
              if (file) setRemoveExistingPhoto(false);
            }}
            onRemovePhoto={() => {
              setSelectedPhotoFile(null);
              if (editing?.photo) setRemoveExistingPhoto(true);
            }}
            uploadProgress={photoUploadProgress}
            disabled={submitting}
          />

          <FormField
            label={t.customers.whatsapp}
            error={fieldErrors.whatsapp}
            hint={t.common.optional}
          >
            <input
              type="text"
              maxLength={20}
              placeholder="5511999998888"
              value={whatsapp}
              onChange={(e) => setWhatsapp(e.target.value)}
              className={inputClassName}
            />
          </FormField>

          <AddressFields
            value={address}
            onChange={setAddress}
            fieldErrors={fieldErrors}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        onConfirm={handleDelete}
        title={t.customers.deleteTitle}
        message={t.customers.deleteMessage}
        confirmLabel={t.common.delete}
        loading={deleting}
      />

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        onConfirm={handleDeactivate}
        title={t.common.cannotDeleteTitle}
        message={t.common.cannotDeleteMessage}
        confirmLabel={t.common.deactivate}
        loading={deactivating}
      />
    </AppShell>
  );
}

export default function CustomersPage() {
  return (
    <Suspense fallback={<LoadingSkeleton rows={5} />}>
      <CustomersContent />
    </Suspense>
  );
}
