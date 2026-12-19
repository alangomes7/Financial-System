"use client";

import React, { useEffect, useState } from "react";
import { Modal } from "@/components/ui/Modal";
import { FormField, inputClassName } from "@/components/ui/FormField";
import { customersApi } from "@/lib/api";
import { ApiError } from "@/lib/api-client";
import { isValidCpf, isValidPhone, onlyDigits } from "@/lib/format";
import { useLocale } from "@/lib/i18n";
import { useToast } from "@/lib/toast-context";
import type { CustomerResponse } from "@/types/api";

interface QuickAddCustomerModalProps {
  open: boolean;
  onClose: () => void;
  onCreated: (customer: CustomerResponse) => void;
}

export function QuickAddCustomerModal({
  open,
  onClose,
  onCreated,
}: QuickAddCustomerModalProps) {
  const { t } = useLocale();
  const toast = useToast();

  const [name, setName] = useState("");
  const [cpf, setCpf] = useState("");
  const [whatsapp, setWhatsapp] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (open) {
      setName("");
      setCpf("");
      setWhatsapp("");
      setFieldErrors({});
      setSubmitting(false);
    }
  }, [open]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    e.stopPropagation();

    const errors: Record<string, string> = {};
    const trimmedName = name.trim();
    const cpfDigits = onlyDigits(cpf);
    const trimmedWhatsapp = whatsapp.trim();

    if (!trimmedName) {
      errors.name = t.quickAdd.customerNameRequired;
    }
    if (!cpfDigits) {
      errors.cpf = t.quickAdd.customerCpfRequired;
    } else if (!isValidCpf(cpf)) {
      errors.cpf = t.quickAdd.customerCpfInvalid;
    }
    if (trimmedWhatsapp && !isValidPhone(trimmedWhatsapp)) {
      errors.whatsapp = t.quickAdd.customerWhatsappInvalid;
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      toast.error(Object.values(errors)[0]);
      return;
    }

    setFieldErrors({});
    setSubmitting(true);
    try {
      const created = await customersApi.create({
        cpf: cpfDigits,
        name: trimmedName,
        whatsapp: trimmedWhatsapp || null,
        photo: null,
        address: null,
      });
      toast.success(t.customers.createdToast);
      onCreated(created);
      onClose();
    } catch (err) {
      if (err instanceof ApiError) {
        toast.error(err.message);
        setFieldErrors(err.getFieldErrorMap());
      } else {
        toast.error(t.common.unexpectedError);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t.quickAdd.customerTitle}
      subtitle={t.quickAdd.customerSubtitle}
      size="sm"
      footer={
        <>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            {t.common.cancel}
          </button>
          <button
            type="submit"
            form="quick-add-customer-form"
            disabled={submitting}
            className="rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
          >
            {submitting ? t.common.saving : t.quickAdd.saveAndSelect}
          </button>
        </>
      }
    >
      <form
        id="quick-add-customer-form"
        onSubmit={(e) => void handleSubmit(e)}
        noValidate
        className="space-y-4"
      >
        <FormField label={t.customers.name} error={fieldErrors.name} required>
          <input
            type="text"
            maxLength={150}
            value={name}
            onChange={(e) => {
              setName(e.target.value);
              if (fieldErrors.name) {
                setFieldErrors((prev) => ({ ...prev, name: "" }));
              }
            }}
            className={inputClassName}
          />
        </FormField>

        <FormField label={t.customers.cpf} error={fieldErrors.cpf} required>
          <input
            type="text"
            maxLength={14}
            placeholder="000.000.000-00"
            value={cpf}
            onChange={(e) => {
              setCpf(e.target.value);
              if (fieldErrors.cpf) {
                setFieldErrors((prev) => ({ ...prev, cpf: "" }));
              }
            }}
            className={inputClassName}
          />
        </FormField>

        <FormField
          label={t.customers.whatsapp}
          hint={t.common.optional}
          error={fieldErrors.whatsapp}
        >
          <input
            type="text"
            maxLength={20}
            placeholder="(11) 99999-8888"
            value={whatsapp}
            onChange={(e) => {
              setWhatsapp(e.target.value);
              if (fieldErrors.whatsapp) {
                setFieldErrors((prev) => ({ ...prev, whatsapp: "" }));
              }
            }}
            className={inputClassName}
          />
        </FormField>
      </form>
    </Modal>
  );
}
