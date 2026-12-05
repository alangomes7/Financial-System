"use client";

import React, { useEffect, useId, useState } from "react";
import { toast } from "react-toastify";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { extractAuthErrorMessage } from "@/lib/auth";
import { Customer } from "@/lib/customers";
import { Sale } from "@/lib/sales";
import {
  buildSaleWhatsAppPreset,
  fetchWhatsAppCustomerPolicy,
  fetchWhatsAppTemplates,
  sendWhatsAppDocumentMessage,
  sendWhatsAppImageMessage,
  sendWhatsAppTextMessage,
  updateWhatsAppCustomerPolicy,
  WhatsAppCustomerPolicy,
  WhatsAppMessage,
  WhatsAppMessagePurpose,
  WhatsAppTemplate,
} from "@/lib/whatsapp";
import { WhatsAppAttachmentUpload } from "./WhatsAppAttachmentUpload";

type ComposerMode = "TEXT" | "DOCUMENT" | "IMAGE";

interface WhatsAppMessageDialogProps {
  open: boolean;
  token: string | null;
  customers: Customer[];
  initialCustomerId?: string | null;
  sale?: Sale | null;
  initialMode?: ComposerMode;
  initialUseLatestSalePdf?: boolean;
  onClose: () => void;
  onSent?: (message: WhatsAppMessage) => void;
}

export function WhatsAppMessageDialog(props: WhatsAppMessageDialogProps) {
  if (!props.open) {
    return null;
  }
  const key = `${props.sale?.id ?? "none"}-${props.initialCustomerId ?? "any"}-${props.initialMode ?? "TEXT"}`;
  return <WhatsAppMessageDialogContent key={key} {...props} />;
}

function WhatsAppMessageDialogContent({
  token,
  customers,
  initialCustomerId,
  sale,
  initialMode = "TEXT",
  initialUseLatestSalePdf = false,
  onClose,
  onSent,
}: WhatsAppMessageDialogProps) {
  const titleId = useId();

  const lockedCustomerId = sale?.customerId ?? initialCustomerId ?? "";
  const [customerId, setCustomerId] = useState(
    lockedCustomerId || customers[0]?.id || "",
  );
  const [mode, setMode] = useState<ComposerMode>(initialMode);
  const [purpose, setPurpose] = useState<WhatsAppMessagePurpose>(
    sale ? "SALES_STATEMENT" : "GENERAL",
  );
  const [useTemplate, setUseTemplate] = useState(false);
  const [templates, setTemplates] = useState<WhatsAppTemplate[]>([]);
  const [selectedTemplateKey, setSelectedTemplateKey] = useState("");
  const [templateParamsText, setTemplateParamsText] = useState("");

  const [text, setText] = useState(() =>
    sale ? buildSaleWhatsAppPreset(sale, "SALES_STATEMENT") : "",
  );
  const [caption, setCaption] = useState(() =>
    sale ? `Comprovante de venda #${sale.id.slice(0, 8).toUpperCase()}` : "",
  );
  const [file, setFile] = useState<File | null>(null);
  const [useLatestSalePdf, setUseLatestSalePdf] = useState(
    Boolean(sale && initialMode === "DOCUMENT" && initialUseLatestSalePdf),
  );

  const [policyState, setPolicyState] = useState<{
    customerId: string;
    data: WhatsAppCustomerPolicy | null;
  } | null>(null);
  const [updatingPolicy, setUpdatingPolicy] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [idempotencyKey, setIdempotencyKey] = useState(() => `wa-${crypto.randomUUID()}`);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    fetchWhatsAppTemplates(token, "APPROVED")
      .then((list) => {
        if (cancelled) return;
        setTemplates(list);
        if (list.length > 0) {
          setSelectedTemplateKey(`${list[0].templateName}::${list[0].languageCode}`);
        }
      })
      .catch(() => {
        // Templates optional when inside 24h window
      });
    return () => {
      cancelled = true;
    };
  }, [token]);

  useEffect(() => {
    if (!token || !customerId) {
      return;
    }
    let cancelled = false;
    fetchWhatsAppCustomerPolicy(token, customerId)
      .then((res) => {
        if (cancelled) return;
        setPolicyState({ customerId, data: res });
        if (!res.withinCustomerServiceWindow && mode === "TEXT" && templates.length > 0) {
          setUseTemplate(true);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setPolicyState({ customerId, data: null });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token, customerId, mode, templates.length]);

  const loadingPolicy = Boolean(token && customerId && policyState?.customerId !== customerId);
  const policy =
    token && customerId && policyState?.customerId === customerId ? policyState.data : null;

  const handleToggleConsent = async (whatsappEnabled: boolean, optedOut: boolean) => {
    if (!token || !customerId) return;
    setUpdatingPolicy(true);
    try {
      const updated = await updateWhatsAppCustomerPolicy(token, customerId, {
        whatsappEnabled,
        optedOut,
      });
      setPolicyState({ customerId, data: updated });
      toast.success("Preferências de WhatsApp do cliente atualizadas.");
    } catch (cause: unknown) {
      toast.error(extractAuthErrorMessage(cause));
    } finally {
      setUpdatingPolicy(false);
    }
  };

  const applyPurposePreset = (nextPurpose: WhatsAppMessagePurpose) => {
    setPurpose(nextPurpose);
    if (
      sale &&
      (nextPurpose === "SALES_STATEMENT" ||
        nextPurpose === "PAYMENT_REMINDER" ||
        nextPurpose === "PAYMENT_CONFIRMATION" ||
        nextPurpose === "GENERAL")
    ) {
      setText(buildSaleWhatsAppPreset(sale, nextPurpose));
    }
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !customerId) {
      toast.error("Selecione um cliente.");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      let sent: WhatsAppMessage;
      if (mode === "TEXT") {
        const [tplName, tplLang] = selectedTemplateKey
          ? selectedTemplateKey.split("::")
          : ["", ""];
        const params = templateParamsText
          .split("\n")
          .map((line) => line.trim())
          .filter(Boolean);
        sent = await sendWhatsAppTextMessage(token, {
          customerId,
          saleId: sale?.id ?? null,
          purpose,
          text: useTemplate ? null : text.trim(),
          templateName: useTemplate ? tplName : null,
          templateLanguage: useTemplate ? tplLang : null,
          templateParameters: useTemplate && params.length > 0 ? params : null,
          idempotencyKey,
        });
      } else if (mode === "DOCUMENT") {
        if (!useLatestSalePdf && !file) {
          throw new Error("Selecione um arquivo PDF ou marque o último PDF gerado da venda.");
        }
        sent = await sendWhatsAppDocumentMessage(token, {
          customerId,
          saleId: sale?.id ?? null,
          purpose,
          caption: caption.trim() || null,
          idempotencyKey,
          file,
          useLatestSalePdf,
        });
      } else {
        if (!file) {
          throw new Error("Selecione uma imagem JPG ou PNG para envio.");
        }
        sent = await sendWhatsAppImageMessage(token, {
          customerId,
          saleId: sale?.id ?? null,
          purpose,
          caption: caption.trim() || null,
          idempotencyKey,
          file,
        });
      }

      toast.success("Mensagem enfileirada na outbox para envio via WhatsApp.");
      setIdempotencyKey(`wa-${crypto.randomUUID()}`);
      onSent?.(sent);
      onClose();
    } catch (cause: unknown) {
      const msg = extractAuthErrorMessage(cause);
      setSubmitError(msg);
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
    >
      <div className="max-h-[92vh] w-full max-w-2xl overflow-y-auto rounded-xl bg-white p-6 shadow-xl">
        <div className="mb-4 flex items-start justify-between gap-3 border-b border-zinc-200 pb-4">
          <div className="flex items-center gap-2.5">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
              <WhatsAppIcon className="h-5 w-5" />
            </span>
            <div>
              <h2 id={titleId} className="text-lg font-semibold text-zinc-900">
                Enviar mensagem via WhatsApp
              </h2>
              <p className="text-xs text-zinc-500">
                {sale
                  ? `Venda #${sale.id.slice(0, 8).toUpperCase()} · ${sale.customerName}`
                  : "Envio multi-tenant via Meta WhatsApp Cloud API"}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-md border border-zinc-300 px-3 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
          >
            Fechar
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="text-xs font-medium text-zinc-700">
              Cliente *
              <select
                disabled={Boolean(lockedCustomerId)}
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 disabled:bg-zinc-100"
              >
                {customers.length === 0 && sale && (
                  <option value={sale.customerId}>{sale.customerName}</option>
                )}
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.colaborador} ({c.numeroContato})
                  </option>
                ))}
              </select>
            </label>

            <label className="text-xs font-medium text-zinc-700">
              Finalidade da mensagem
              <select
                value={purpose}
                onChange={(e) =>
                  applyPurposePreset(e.target.value as WhatsAppMessagePurpose)
                }
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
              >
                <option value="SALES_STATEMENT">Comprovante / demonstrativo de venda</option>
                <option value="PAYMENT_REMINDER">Lembrete de pagamento</option>
                <option value="PAYMENT_CONFIRMATION">Confirmação de pagamento</option>
                <option value="GENERAL">Comunicação geral</option>
              </select>
            </label>
          </div>

          {loadingPolicy ? (
            <p className="text-xs text-zinc-500">Verificando opt-in e janela de 24h...</p>
          ) : (
            policy && (
              <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-3 text-xs">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="font-semibold text-zinc-900">
                      Destino: {policy.normalizedPhone ? `+${policy.normalizedPhone}` : "Telefone inválido"}
                    </span>
                    <span className="mx-2 text-zinc-300">|</span>
                    <span
                      className={
                        policy.optedOut || !policy.whatsappEnabled
                          ? "font-semibold text-red-700"
                          : "font-semibold text-emerald-700"
                      }
                    >
                      {policy.optedOut
                        ? "Cliente optou por não receber (Opt-out)"
                        : policy.whatsappEnabled
                          ? "Opt-in ativo"
                          : "Sem opt-in WhatsApp"}
                    </span>
                    <span className="mx-2 text-zinc-300">|</span>
                    <span
                      className={
                        policy.withinCustomerServiceWindow
                          ? "text-emerald-700"
                          : "text-amber-800"
                      }
                    >
                      {policy.withinCustomerServiceWindow
                        ? "Janela de 24h aberta (texto/mídia liberados)"
                        : "Fora da janela de 24h (use template aprovado Meta)"}
                    </span>
                  </div>
                  <div className="flex items-center gap-2">
                    {(!policy.whatsappEnabled || policy.optedOut) && (
                      <button
                        type="button"
                        disabled={updatingPolicy}
                        onClick={() => void handleToggleConsent(true, false)}
                        className="rounded border border-emerald-300 bg-emerald-50 px-2.5 py-1 font-medium text-emerald-800 hover:bg-emerald-100"
                      >
                        Registrar opt-in
                      </button>
                    )}
                    {policy.whatsappEnabled && !policy.optedOut && (
                      <button
                        type="button"
                        disabled={updatingPolicy}
                        onClick={() => void handleToggleConsent(false, true)}
                        className="rounded border border-zinc-300 bg-white px-2.5 py-1 font-medium text-zinc-700 hover:bg-zinc-100"
                      >
                        Marcar opt-out
                      </button>
                    )}
                  </div>
                </div>
              </div>
            )
          )}

          <div className="flex gap-2 border-b border-zinc-200 pb-2">
            {(
              [
                { id: "TEXT", label: "Texto / Template" },
                { id: "DOCUMENT", label: "Documento PDF" },
                { id: "IMAGE", label: "Imagem (JPG/PNG)" },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setMode(tab.id)}
                className={`rounded-md px-3 py-1.5 text-xs font-medium ${
                  mode === tab.id
                    ? "bg-zinc-900 text-white"
                    : "bg-zinc-100 text-zinc-700 hover:bg-zinc-200"
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          {mode === "TEXT" ? (
            <div className="space-y-3">
              <label className="flex items-center gap-2 text-xs font-medium text-zinc-700">
                <input
                  type="checkbox"
                  checked={useTemplate}
                  onChange={(e) => setUseTemplate(e.target.checked)}
                />
                Usar template aprovado da Meta (obrigatório fora da janela de 24h)
              </label>

              {useTemplate ? (
                <div className="space-y-3">
                  <label className="block text-xs font-medium text-zinc-700">
                    Template aprovado *
                    <select
                      value={selectedTemplateKey}
                      onChange={(e) => setSelectedTemplateKey(e.target.value)}
                      className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                    >
                      {templates.length === 0 && (
                        <option value="">
                          Nenhum template APPROVED sincronizado
                        </option>
                      )}
                      {templates.map((t) => (
                        <option
                          key={t.id}
                          value={`${t.templateName}::${t.languageCode}`}
                        >
                          {t.templateName} ({t.languageCode}) — {t.category}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="block text-xs font-medium text-zinc-700">
                    Parâmetros do corpo (um por linha, opcional)
                    <textarea
                      rows={3}
                      value={templateParamsText}
                      onChange={(e) => setTemplateParamsText(e.target.value)}
                      placeholder={"Maria Silva\nR$ 250,00\n15/12/2026"}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm text-zinc-900"
                    />
                  </label>
                </div>
              ) : (
                <label className="block text-xs font-medium text-zinc-700">
                  Mensagem *
                  <textarea
                    rows={6}
                    maxLength={4096}
                    required
                    value={text}
                    onChange={(e) => setText(e.target.value)}
                    placeholder="Digite a mensagem para o cliente..."
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm text-zinc-900"
                  />
                </label>
              )}
            </div>
          ) : (
            <div className="space-y-3">
              <WhatsAppAttachmentUpload
                mode={mode}
                file={file}
                onFileChange={setFile}
                saleId={sale?.id}
                useLatestSalePdf={useLatestSalePdf}
                onUseLatestSalePdfChange={setUseLatestSalePdf}
                disabled={submitting}
              />
              <label className="block text-xs font-medium text-zinc-700">
                Legenda (opcional)
                <input
                  maxLength={1024}
                  value={caption}
                  onChange={(e) => setCaption(e.target.value)}
                  placeholder="Descrição exibida junto ao anexo..."
                  className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm text-zinc-900"
                />
              </label>
            </div>
          )}

          {submitError && (
            <div
              role="alert"
              className="rounded-md border border-red-200 bg-red-50 p-3 text-xs text-red-800"
            >
              {submitError}
            </div>
          )}

          <div className="flex justify-end gap-2 border-t border-zinc-200 pt-4">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="rounded-md border border-zinc-300 px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting || !customerId}
              className="inline-flex items-center gap-2 rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50"
            >
              <WhatsAppIcon className="h-4 w-4" />
              {submitting ? "Enfileirando..." : "Enviar via WhatsApp"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
