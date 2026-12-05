"use client";

import React, { useEffect, useId, useRef, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { extractAuthErrorMessage } from "@/lib/auth";
import {
  DEFAULT_MAX_ATTACHMENTS_PER_REMINDER,
  DEFAULT_MAX_ATTACHMENT_SIZE_BYTES,
  fetchReminderComposeContext,
  Reminder,
  ReminderComposeContext,
  sendWhatsAppReminder,
  validateReminderAttachmentFile,
} from "@/lib/reminders";
import { WhatsAppIcon } from "./whatsapp-icon";

interface SelectedAttachment {
  id: string;
  file: File;
  previewUrl: string;
  isImage: boolean;
}

interface WhatsAppReminderModalProps {
  open: boolean;
  token: string | null;
  saleId: string | null;
  initialReceivableId?: string | null;
  onClose: () => void;
  onReminderCreated?: (reminder: Reminder) => void;
}

function formatMoney(value: string | null | undefined): string {
  const num = Number(value ?? 0);
  if (Number.isNaN(num)) return "R$ 0,00";
  return num.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

function formatDate(dateStr: string | null | undefined): string {
  if (!dateStr) return "—";
  const parts = dateStr.split("-");
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : dateStr;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function WhatsAppReminderModal(props: WhatsAppReminderModalProps) {
  if (!props.open) {
    return null;
  }
  const modalKey = `${props.saleId ?? "none"}-${props.initialReceivableId ?? "all"}`;
  return <WhatsAppReminderModalContent key={modalKey} {...props} />;
}

function WhatsAppReminderModalContent({
  token,
  saleId,
  initialReceivableId,
  onClose,
  onReminderCreated,
}: WhatsAppReminderModalProps) {
  const titleId = useId();
  const fileInputId = useId();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const selectedRef = useRef<SelectedAttachment[]>([]);

  const [selectedReceivableId, setSelectedReceivableId] = useState<string>(
    initialReceivableId ?? "",
  );
  const [context, setContext] = useState<ReminderComposeContext | null>(null);
  const [isLoadingContext, setIsLoadingContext] = useState(Boolean(token && saleId));
  const [contextError, setContextError] = useState<string | null>(null);

  const [message, setMessage] = useState("");
  const [hasEditedMessage, setHasEditedMessage] = useState(false);
  const [attachments, setAttachments] = useState<SelectedAttachment[]>([]);
  const [previewItem, setPreviewItem] = useState<SelectedAttachment | null>(null);
  const [isDragging, setIsDragging] = useState(false);

  const [isSubmitting, setIsSubmitting] = useState(false);
  const [deliveryError, setDeliveryError] = useState<string | null>(null);

  useEffect(() => {
    selectedRef.current = attachments;
  }, [attachments]);

  useEffect(() => {
    return () => {
      selectedRef.current.forEach((item) => URL.revokeObjectURL(item.previewUrl));
    };
  }, []);

  useEffect(() => {
    if (!token || !saleId) return;
    let cancelled = false;

    fetchReminderComposeContext(token, saleId, selectedReceivableId || null)
      .then((data) => {
        if (cancelled) return;
        setContext(data);
        setContextError(null);
        setMessage((current) => (hasEditedMessage ? current : data.suggestedMessage));
        setIsLoadingContext(false);
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        setContextError(extractAuthErrorMessage(error));
        setIsLoadingContext(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token, saleId, selectedReceivableId, hasEditedMessage]);

  const maxSizeBytes = context?.maxAttachmentSizeBytes ?? DEFAULT_MAX_ATTACHMENT_SIZE_BYTES;
  const maxFiles = context?.maxAttachmentsPerReminder ?? DEFAULT_MAX_ATTACHMENTS_PER_REMINDER;

  const addFiles = (fileList: FileList | null) => {
    if (!fileList || fileList.length === 0) return;
    const incoming = Array.from(fileList);
    const next: SelectedAttachment[] = [];

    for (const file of incoming) {
      if (attachments.length + next.length >= maxFiles) {
        toast.error(`Limite máximo de ${maxFiles} anexos por lembrete.`);
        break;
      }
      const validationError = validateReminderAttachmentFile(file, maxSizeBytes);
      if (validationError) {
        toast.error(validationError);
        continue;
      }
      const previewUrl = URL.createObjectURL(file);
      const isImage = file.type.startsWith("image/");
      next.push({
        id: `${file.name}-${file.size}-${crypto.randomUUID()}`,
        file,
        previewUrl,
        isImage,
      });
    }

    if (next.length > 0) {
      setAttachments((current) => [...current, ...next]);
    }
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
  };

  const removeAttachment = (id: string) => {
    setAttachments((current) => {
      const target = current.find((item) => item.id === id);
      if (target) {
        URL.revokeObjectURL(target.previewUrl);
      }
      return current.filter((item) => item.id !== id);
    });
    if (previewItem?.id === id) {
      setPreviewItem(null);
    }
  };

  const handleClose = () => {
    attachments.forEach((item) => URL.revokeObjectURL(item.previewUrl));
    onClose();
  };

  const handleSubmit = async (sendNow: boolean) => {
    if (!token || !saleId) return;
    if (!message.trim()) {
      toast.error("Informe a mensagem do lembrete.");
      return;
    }
    if (!context?.normalizedWhatsAppPhone) {
      toast.error("Cadastre um número de WhatsApp válido para o cliente antes de continuar.");
      return;
    }

    setIsSubmitting(true);
    setDeliveryError(null);
    try {
      const created = await sendWhatsAppReminder(token, {
        saleId,
        receivableId: selectedReceivableId || null,
        message: message.trim(),
        sendNow,
        files: attachments.map((item) => item.file),
      });

      onReminderCreated?.(created);

      if (created.status === "DRAFT") {
        toast.info("Rascunho de lembrete salvo com sucesso.");
        handleClose();
        return;
      }

      if (created.status === "FAILED") {
        const reason =
          created.lastError || "Falha ao enviar o lembrete pela WhatsApp Cloud API.";
        setDeliveryError(reason);
        toast.error(`Não foi possível enviar o lembrete: ${reason}`);
        return;
      }

      toast.success("Lembrete enviado via WhatsApp com sucesso.");
      handleClose();
    } catch (error: unknown) {
      const errMsg = extractAuthErrorMessage(error);
      setDeliveryError(errMsg);
      toast.error(errMsg);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
    >
      <div className="max-h-[92vh] w-full max-w-3xl overflow-y-auto rounded-lg bg-white p-6 shadow-xl">
        <div className="mb-4 flex items-start justify-between gap-4 border-b border-zinc-200 pb-4">
          <div className="flex items-center gap-2.5">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
              <WhatsAppIcon className="h-5 w-5" />
            </span>
            <div>
              <h2 id={titleId} className="text-lg font-semibold text-zinc-900">
                Enviar lembrete via WhatsApp
              </h2>
              <p className="text-xs text-zinc-500">
                Revise o número, edite a mensagem e selecione anexos antes de confirmar o envio.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={handleClose}
            disabled={isSubmitting}
            className="rounded border border-zinc-300 px-3 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
          >
            Fechar
          </button>
        </div>

        {isLoadingContext ? (
          <p className="py-10 text-center text-sm text-zinc-500">
            Carregando dados do cliente e da venda...
          </p>
        ) : contextError ? (
          <div className="rounded-md border border-red-200 bg-red-50 p-4 text-sm text-red-800">
            {contextError}
          </div>
        ) : context ? (
          <div className="space-y-5">
            {!context.whatsappConfigured && (
              <div
                role="alert"
                className="rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900"
              >
                <p className="font-semibold">
                  WhatsApp Business Cloud API não configurado no servidor
                </p>
                <p className="mt-1">
                  Configure as variáveis de ambiente{" "}
                  <code>WHATSAPP_API_URL</code>, <code>WHATSAPP_ACCESS_TOKEN</code> e{" "}
                  <code>WHATSAPP_PHONE_NUMBER_ID</code> para habilitar entregas reais. Tentativas
                  de envio sem credenciais serão registradas honestamente como{" "}
                  <strong>Falhou</strong>.
                </p>
              </div>
            )}

            {/* 1. Customer & WhatsApp Number + Sale Summary */}
            <div className="grid gap-3 rounded-md border border-zinc-200 bg-zinc-50 p-4 text-sm sm:grid-cols-2">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-zinc-500">
                  Cliente e WhatsApp
                </p>
                <p className="mt-1 font-semibold text-zinc-900">{context.customerName}</p>
                {context.normalizedWhatsAppPhone ? (
                  <p className="mt-0.5 text-xs text-zinc-700">
                    Número cadastrado:{" "}
                    <span className="font-medium text-emerald-800">
                      {context.customerPhone}
                    </span>{" "}
                    <span className="text-zinc-500">
                      (WhatsApp: +{context.normalizedWhatsAppPhone})
                    </span>
                  </p>
                ) : (
                  <div className="mt-1 rounded border border-red-200 bg-red-50 p-2 text-xs text-red-800">
                    Número de WhatsApp ausente ou inválido ({context.customerPhone || "não informado"}).{" "}
                    <Link href="/customers" className="font-semibold underline">
                      Atualizar cadastro do cliente
                    </Link>
                  </div>
                )}
              </div>

              <div className="grid grid-cols-3 gap-2 text-xs">
                <div>
                  <p className="text-zinc-500">Total da venda</p>
                  <p className="font-semibold text-zinc-900">
                    {formatMoney(context.saleTotalAmount)}
                  </p>
                </div>
                <div>
                  <p className="text-zinc-500">Já pago</p>
                  <p className="font-semibold text-emerald-700">
                    {formatMoney(context.saleAllocatedAmount)}
                  </p>
                </div>
                <div>
                  <p className="text-zinc-500">Em aberto</p>
                  <p className="font-semibold text-zinc-900">
                    {formatMoney(context.saleOutstandingAmount)}
                  </p>
                </div>
                {context.installmentNumber != null && (
                  <div className="col-span-3 border-t border-zinc-200 pt-1.5 text-zinc-700">
                    Parcela selecionada: <strong>{context.installmentNumber}/{context.installmentCount}</strong>{" "}
                    · Valor da parcela: {formatMoney(context.installmentAmount)} · Saldo:{" "}
                    <strong>{formatMoney(context.installmentOutstandingAmount)}</strong> · Vencimento:{" "}
                    <strong>{formatDate(context.installmentDueDate)}</strong>
                  </div>
                )}
              </div>
            </div>

            {context.openInstallments.length > 0 && (
              <div>
                <label className="block text-sm font-medium text-zinc-700">
                  Referência do lembrete (venda ou parcela em aberto)
                  <select
                    className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                    value={selectedReceivableId}
                    onChange={(event) => {
                      setIsLoadingContext(true);
                      setSelectedReceivableId(event.target.value);
                      setHasEditedMessage(false);
                    }}
                  >
                    <option value="">
                      Venda completa (Saldo total em aberto:{" "}
                      {formatMoney(context.saleOutstandingAmount)})
                    </option>
                    {context.openInstallments.map((inst) => (
                      <option key={inst.id} value={inst.id}>
                        Parcela {inst.installmentNumber}/{inst.installmentCount} · Venc.:{" "}
                        {formatDate(inst.dueDate)} · Aberto: {formatMoney(inst.outstandingAmount)}
                        {inst.overdue ? " (Vencida)" : ""}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
            )}

            {/* 2. Editable Message */}
            <div>
              <div className="mb-1 flex items-center justify-between">
                <label
                  htmlFor="whatsapp-reminder-message"
                  className="text-sm font-medium text-zinc-700"
                >
                  Mensagem do lembrete *
                </label>
                <div className="flex items-center gap-3 text-xs">
                  {hasEditedMessage && (
                    <button
                      type="button"
                      onClick={() => {
                        setMessage(context.suggestedMessage);
                        setHasEditedMessage(false);
                      }}
                      className="font-medium text-zinc-600 underline hover:text-zinc-900"
                    >
                      Restaurar mensagem sugerida
                    </button>
                  )}
                  <span className="text-zinc-500">{message.length} / 4096</span>
                </div>
              </div>
              <textarea
                id="whatsapp-reminder-message"
                rows={9}
                maxLength={4096}
                value={message}
                onChange={(event) => {
                  setMessage(event.target.value);
                  setHasEditedMessage(true);
                }}
                className="block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 focus:border-emerald-600 focus:outline-none focus:ring-1 focus:ring-emerald-600"
                placeholder="Digite ou ajuste a mensagem do lembrete..."
              />
            </div>

            {/* 3. Attachment Upload Area */}
            <div>
              <label
                htmlFor={fileInputId}
                className="mb-1.5 block text-sm font-medium text-zinc-700"
              >
                Anexos (opcional)
              </label>
              <div
                onDragOver={(event) => {
                  event.preventDefault();
                  setIsDragging(true);
                }}
                onDragLeave={() => setIsDragging(false)}
                onDrop={(event) => {
                  event.preventDefault();
                  setIsDragging(false);
                  addFiles(event.dataTransfer.files);
                }}
                className={`rounded-md border-2 border-dashed p-4 text-center transition-colors ${
                  isDragging
                    ? "border-emerald-500 bg-emerald-50"
                    : "border-zinc-300 bg-zinc-50"
                }`}
              >
                <input
                  id={fileInputId}
                  ref={fileInputRef}
                  type="file"
                  multiple
                  accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                  onChange={(event) => addFiles(event.target.files)}
                  className="hidden"
                />
                <p className="text-sm text-zinc-700">
                  Arraste arquivos aqui ou{" "}
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="font-semibold text-emerald-700 underline hover:text-emerald-800"
                  >
                    selecione do computador
                  </button>
                </p>
                <p className="mt-1 text-xs text-zinc-500">
                  Formatos aceitos: PDF, JPG, JPEG e PNG · Máximo {formatBytes(maxSizeBytes)} por
                  arquivo (até {maxFiles} anexos).
                </p>
              </div>
            </div>

            {/* 4. Selected Attachments List */}
            {attachments.length > 0 && (
              <div>
                <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-zinc-500">
                  Anexos selecionados ({attachments.length})
                </p>
                <ul className="divide-y divide-zinc-200 rounded-md border border-zinc-200 bg-white">
                  {attachments.map((item) => (
                    <li
                      key={item.id}
                      className="flex items-center justify-between gap-3 px-3 py-2 text-sm"
                    >
                      <div className="flex min-w-0 items-center gap-3">
                        {item.isImage ? (
                          // eslint-disable-next-line @next/next/no-img-element
                          <img
                            src={item.previewUrl}
                            alt={item.file.name}
                            className="h-10 w-10 shrink-0 rounded border border-zinc-200 object-cover"
                          />
                        ) : (
                          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded border border-red-200 bg-red-50 text-xs font-bold text-red-700">
                            PDF
                          </span>
                        )}
                        <div className="min-w-0">
                          <p className="truncate font-medium text-zinc-900">{item.file.name}</p>
                          <p className="text-xs text-zinc-500">
                            {item.file.type || "documento"} · {formatBytes(item.file.size)}
                          </p>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-2">
                        <button
                          type="button"
                          onClick={() => setPreviewItem(item)}
                          className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
                        >
                          Visualizar
                        </button>
                        <button
                          type="button"
                          onClick={() => removeAttachment(item.id)}
                          className="rounded border border-red-200 px-2.5 py-1 text-xs font-medium text-red-700 hover:bg-red-50"
                        >
                          Remover
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {previewItem && (
              <div className="rounded-md border border-zinc-300 bg-zinc-50 p-3">
                <div className="mb-2 flex items-center justify-between">
                  <p className="text-xs font-semibold text-zinc-800">
                    Pré-visualização: {previewItem.file.name}
                  </p>
                  <button
                    type="button"
                    onClick={() => setPreviewItem(null)}
                    className="text-xs font-medium text-zinc-600 underline"
                  >
                    Fechar pré-visualização
                  </button>
                </div>
                {previewItem.isImage ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img
                    src={previewItem.previewUrl}
                    alt={previewItem.file.name}
                    className="max-h-72 rounded border border-zinc-200 object-contain"
                  />
                ) : (
                  <iframe
                    src={previewItem.previewUrl}
                    title={previewItem.file.name}
                    className="h-80 w-full rounded border border-zinc-200 bg-white"
                  />
                )}
              </div>
            )}

            {deliveryError && (
              <div
                role="alert"
                className="rounded-md border border-red-200 bg-red-50 p-3 text-xs text-red-800"
              >
                <p className="font-semibold">Envio não concluído</p>
                <p className="mt-0.5">{deliveryError}</p>
                <p className="mt-1 text-red-700">
                  O registro foi salvo no histórico com status <strong>Falhou</strong>.
                </p>
              </div>
            )}

            {/* 5. Action Buttons */}
            <div className="flex flex-wrap items-center justify-end gap-2 border-t border-zinc-200 pt-4">
              <button
                type="button"
                onClick={handleClose}
                disabled={isSubmitting}
                className="rounded-md border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={isSubmitting || !context.normalizedWhatsAppPhone || !message.trim()}
                onClick={() => void handleSubmit(false)}
                className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-800 hover:bg-zinc-50 disabled:opacity-50"
              >
                Salvar rascunho
              </button>
              <button
                type="button"
                disabled={isSubmitting || !context.normalizedWhatsAppPhone || !message.trim()}
                onClick={() => void handleSubmit(true)}
                className="inline-flex items-center gap-2 rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
              >
                <WhatsAppIcon className="h-4 w-4" />
                {isSubmitting ? "Enviando..." : "Enviar lembrete"}
              </button>
            </div>
          </div>
        ) : null}
      </div>
    </div>
  );
}
