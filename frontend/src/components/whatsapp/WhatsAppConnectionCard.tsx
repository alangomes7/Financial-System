"use client";

import React, { useState } from "react";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { extractAuthErrorMessage } from "@/lib/auth";
import { Customer } from "@/lib/customers";
import {
  disconnectWhatsAppIntegration,
  sanitizeWhatsAppCompanyError,
  sendWhatsAppTestMessage,
  syncWhatsAppTemplates,
  verifyWhatsAppConnection,
  WHATSAPP_UNAVAILABLE_MESSAGE,
  WhatsAppIntegration,
  WhatsAppSetupStatus,
  WhatsAppTemplate,
} from "@/lib/whatsapp";
import { WhatsAppStatusBadge } from "./WhatsAppStatusBadge";

interface WhatsAppConnectionCardProps {
  token: string | null;
  integration: WhatsAppIntegration | null;
  setupStatus: WhatsAppSetupStatus | null;
  loading: boolean;
  customers: Customer[];
  approvedTemplates: WhatsAppTemplate[];
  onIntegrationChanged: (integration: WhatsAppIntegration) => void;
  onRefresh: () => void;
  onStartReconnect: () => void;
  onTemplatesSynced?: (templates: WhatsAppTemplate[]) => void;
  onTestSent?: () => void;
}

function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const dt = new Date(iso);
  return Number.isNaN(dt.getTime()) ? iso : dt.toLocaleString("pt-BR");
}

function CapabilityItem({
  title,
  description,
  enabled,
  badgeLabel,
}: {
  title: string;
  description: string;
  enabled: boolean;
  badgeLabel: string;
}) {
  return (
    <div className="flex items-start justify-between gap-3 rounded-lg border border-zinc-200 bg-zinc-50/70 p-4">
      <div>
        <p className="text-sm font-medium text-zinc-900">{title}</p>
        <p className="mt-0.5 text-xs text-zinc-600">{description}</p>
      </div>
      <span
        className={`shrink-0 rounded-full px-2.5 py-0.5 text-xs font-medium ${
          enabled
            ? "border border-emerald-200 bg-emerald-50 text-emerald-800"
            : "border border-zinc-200 bg-zinc-100 text-zinc-600"
        }`}
      >
        {badgeLabel}
      </span>
    </div>
  );
}

export function WhatsAppConnectionCard({
  token,
  integration,
  setupStatus,
  loading,
  customers,
  approvedTemplates,
  onIntegrationChanged,
  onRefresh,
  onStartReconnect,
  onTemplatesSynced,
  onTestSent,
}: WhatsAppConnectionCardProps) {
  const [disconnectOpen, setDisconnectOpen] = useState(false);
  const [disconnecting, setDisconnecting] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [syncingTemplates, setSyncingTemplates] = useState(false);

  const [testCustomerId, setTestCustomerId] = useState("");
  const [testText, setTestText] = useState(
    "Mensagem de teste enviada via WhatsApp Business.",
  );
  const [testTemplateKey, setTestTemplateKey] = useState("");
  const [sendingTest, setSendingTest] = useState(false);

  const handleVerifyConnection = async () => {
    if (!token) return;
    setVerifying(true);
    try {
      const verified = await verifyWhatsAppConnection(token);
      onIntegrationChanged(verified);
      toast.success("Conexão verificada com sucesso junto à Meta.");
      onRefresh();
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setVerifying(false);
    }
  };

  const handleDisconnect = async () => {
    if (!token) return;
    setDisconnecting(true);
    try {
      await disconnectWhatsAppIntegration(token);
      toast.info("WhatsApp desconectado.");
      setDisconnectOpen(false);
      onRefresh();
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setDisconnecting(false);
    }
  };

  const handleSyncTemplates = async () => {
    if (!token) return;
    setSyncingTemplates(true);
    try {
      const synced = await syncWhatsAppTemplates(token);
      onTemplatesSynced?.(synced);
      toast.success(`${synced.length} template(s) sincronizado(s) com a Meta.`);
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setSyncingTemplates(false);
    }
  };

  const handleSendTest = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token) return;
    const targetCustomerId = testCustomerId || customers[0]?.id;
    if (!targetCustomerId) {
      toast.error("Selecione um cliente para enviar a mensagem de teste.");
      return;
    }

    setSendingTest(true);
    try {
      const [templateName, templateLanguage] = testTemplateKey
        ? testTemplateKey.split("::")
        : ["", ""];
      await sendWhatsAppTestMessage(token, {
        customerId: targetCustomerId,
        text: templateName ? undefined : testText.trim(),
        templateName: templateName || undefined,
        templateLanguage: templateLanguage || undefined,
        idempotencyKey: `test-${crypto.randomUUID()}`,
      });
      toast.success("Mensagem de teste enviada para a fila de disparo.");
      onTestSent?.();
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setSendingTest(false);
    }
  };

  const connected = Boolean(integration?.connected);
  const platformConfigured = Boolean(
    setupStatus?.platformConfigured ?? integration?.platformConfigured ?? integration?.serverConfigured,
  );
  const capabilities = setupStatus?.capabilities ?? {
    textMessages: connected,
    pdfDocuments: connected,
    images: connected,
    approvedTemplates: connected && approvedTemplates.length > 0,
    approvedTemplateCount: approvedTemplates.length,
  };

  if (loading) {
    return (
      <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
        <p className="text-sm text-zinc-500">Carregando status da integração WhatsApp...</p>
      </section>
    );
  }

  return (
    <div className="space-y-6">
      {/* Section 1: Connection Status */}
      <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
        <div className="flex flex-wrap items-start justify-between gap-4 border-b border-zinc-100 pb-4">
          <div className="flex items-center gap-3">
            <span className="flex h-10 w-10 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
              <WhatsAppIcon className="h-5 w-5" />
            </span>
            <div>
              <h2 className="text-lg font-semibold text-zinc-900">Status da conexão</h2>
              <p className="text-xs text-zinc-500">
                Informações da conta WhatsApp Business conectada para esta empresa.
              </p>
            </div>
          </div>
          {integration && (
            <WhatsAppStatusBadge kind="integration" status={integration.status} />
          )}
        </div>

        <div className="mt-4 grid gap-4 rounded-lg border border-zinc-200 bg-zinc-50 p-4 text-sm sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <p className="text-xs text-zinc-500">Número comercial</p>
            <p className="mt-1 font-semibold text-zinc-900">
              {integration?.displayPhoneNumber || integration?.phoneNumberId || "—"}
            </p>
          </div>
          <div>
            <p className="text-xs text-zinc-500">Conta WhatsApp Business</p>
            <p className="mt-1 font-medium text-zinc-900">
              {integration?.verifiedName ||
                integration?.businessAccountName ||
                "Não informado"}
            </p>
            <p className="text-xs text-zinc-500">
              ID: {integration?.businessAccountId || "—"}
              {integration?.businessAccountStatus
                ? ` · ${integration.businessAccountStatus}`
                : ""}
            </p>
          </div>
          <div>
            <p className="text-xs text-zinc-500">Conectado em</p>
            <p className="mt-1 text-zinc-800">{formatDateTime(integration?.connectedAt)}</p>
          </div>
          <div>
            <p className="text-xs text-zinc-500">Última verificação</p>
            <p className="mt-1 text-zinc-800">
              {formatDateTime(integration?.lastVerifiedAt ?? integration?.updatedAt)}
            </p>
            <p className="text-xs text-zinc-500">
              Webhooks: {integration?.webhookSubscribed ? "Ativo" : "Pendente"}
            </p>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-3">
          <button
            type="button"
            disabled={verifying || !connected}
            onClick={() => void handleVerifyConnection()}
            className="rounded-md bg-emerald-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-800 disabled:opacity-50"
          >
            {verifying ? "Testando conexão..." : "Testar conexão"}
          </button>
          <button
            type="button"
            onClick={onStartReconnect}
            className="rounded-md border border-zinc-300 bg-white px-3.5 py-2 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
          >
            Reconectar WhatsApp
          </button>
          <button
            type="button"
            disabled={syncingTemplates || !connected}
            onClick={() => void handleSyncTemplates()}
            className="rounded-md border border-zinc-300 bg-white px-3.5 py-2 text-xs font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
          >
            {syncingTemplates ? "Sincronizando..." : "Sincronizar templates Meta"}
          </button>
          <button
            type="button"
            disabled={!connected}
            onClick={() => setDisconnectOpen(true)}
            className="rounded-md border border-red-200 bg-red-50 px-3.5 py-2 text-xs font-medium text-red-700 hover:bg-red-100 disabled:opacity-50"
          >
            Desconectar WhatsApp
          </button>
        </div>

        <form
          onSubmit={handleSendTest}
          className="mt-5 rounded-lg border border-zinc-200 bg-zinc-50/70 p-4"
        >
          <h3 className="text-sm font-semibold text-zinc-900">
            Enviar mensagem de teste para um cliente
          </h3>
          <p className="mt-0.5 text-xs text-zinc-500">
            Valide o envio real respeitando opt-in, janela de 24h e templates aprovados.
          </p>
          <div className="mt-3 grid gap-3 sm:grid-cols-3">
            <label className="text-xs font-medium text-zinc-700">
              Cliente de destino
              <select
                value={testCustomerId || customers[0]?.id || ""}
                onChange={(e) => setTestCustomerId(e.target.value)}
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
              >
                {customers.length === 0 && <option value="">Nenhum cliente ativo</option>}
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.colaborador} ({c.numeroContato})
                  </option>
                ))}
              </select>
            </label>

            <label className="text-xs font-medium text-zinc-700">
              Template aprovado (opcional)
              <select
                value={testTemplateKey}
                onChange={(e) => setTestTemplateKey(e.target.value)}
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
              >
                <option value="">Texto livre (dentro da janela de 24h)</option>
                {approvedTemplates.map((t) => (
                  <option key={t.id} value={`${t.templateName}::${t.languageCode}`}>
                    {t.templateName} ({t.languageCode})
                  </option>
                ))}
              </select>
            </label>

            {!testTemplateKey && (
              <label className="text-xs font-medium text-zinc-700">
                Texto do teste
                <input
                  value={testText}
                  onChange={(e) => setTestText(e.target.value)}
                  className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900"
                />
              </label>
            )}
          </div>
          <div className="mt-3 flex justify-end">
            <button
              type="submit"
              disabled={sendingTest || customers.length === 0 || !connected}
              className="rounded-md bg-zinc-900 px-4 py-2 text-xs font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
            >
              {sendingTest ? "Enviando..." : "Disparar teste"}
            </button>
          </div>
        </form>
      </section>

      {/* Section 2: Messaging Capabilities */}
      <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
        <div className="mb-4">
          <h2 className="text-base font-semibold text-zinc-900">
            Recursos de mensageria
          </h2>
          <p className="text-xs text-zinc-500">
            Capacidades habilitadas para a conta WhatsApp Business da sua empresa.
          </p>
        </div>

        <div className="grid gap-3 md:grid-cols-2">
          <CapabilityItem
            title="Mensagens de texto"
            description="Envio de mensagens personalizadas durante a janela de atendimento de 24 horas."
            enabled={capabilities.textMessages}
            badgeLabel={capabilities.textMessages ? "Disponível" : "Indisponível"}
          />
          <CapabilityItem
            title="Documentos PDF"
            description="Envio de demonstrativos de venda, recibos e anexos em PDF (até 16 MB)."
            enabled={capabilities.pdfDocuments}
            badgeLabel={capabilities.pdfDocuments ? "Disponível" : "Indisponível"}
          />
          <CapabilityItem
            title="Imagens"
            description="Envio de imagens JPG e PNG para clientes (até 5 MB)."
            enabled={capabilities.images}
            badgeLabel={capabilities.images ? "Disponível" : "Indisponível"}
          />
          <CapabilityItem
            title="Templates aprovados pela Meta"
            description="Necessário para iniciar conversas ou enviar lembretes fora da janela de 24h."
            enabled={capabilities.approvedTemplates}
            badgeLabel={
              capabilities.approvedTemplates
                ? `${capabilities.approvedTemplateCount} aprovado(s)`
                : "Nenhum aprovado"
            }
          />
        </div>
      </section>

      {/* Section 3: Troubleshooting */}
      <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
        <div className="mb-4">
          <h2 className="text-base font-semibold text-zinc-900">
            Solução de problemas
          </h2>
          <p className="text-xs text-zinc-500">
            Orientações práticas caso encontre alguma dificuldade no envio ou na conexão.
          </p>
        </div>

        <div className="space-y-3 text-xs">
          {!platformConfigured && (
            <div
              role="alert"
              className="rounded-lg border border-amber-300 bg-amber-50 p-3.5 text-amber-900"
            >
              {WHATSAPP_UNAVAILABLE_MESSAGE}
            </div>
          )}

          {integration?.lastError && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 p-3.5 text-red-800"
            >
              <p className="font-semibold">Aviso recente da conexão</p>
              <p className="mt-1">{sanitizeWhatsAppCompanyError(integration.lastError)}</p>
            </div>
          )}

          <div className="grid gap-3 md:grid-cols-3">
            <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-3.5">
              <p className="font-semibold text-zinc-900">Cliente fora da janela de 24h</p>
              <p className="mt-1 text-zinc-600">
                Quando o cliente não enviou mensagem nas últimas 24 horas, utilize um template
                com status <strong>APPROVED</strong> para iniciar o contato.
              </p>
            </div>
            <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-3.5">
              <p className="font-semibold text-zinc-900">Permissão e número do cliente</p>
              <p className="mt-1 text-zinc-600">
                Confirme se o cliente possui telefone válido com DDD e não solicitou cancelamento
                de recebimento (opt-out).
              </p>
            </div>
            <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-3.5">
              <p className="font-semibold text-zinc-900">Credenciais expiradas ou revogadas</p>
              <p className="mt-1 text-zinc-600">
                Se o envio falhar por autorização, clique em <strong>Testar conexão</strong> ou{" "}
                <strong>Reconectar WhatsApp</strong> para renovar as permissões na Meta.
              </p>
            </div>
          </div>
        </div>
      </section>

      <ConfirmDialog
        open={disconnectOpen}
        title="Desconectar WhatsApp Business"
        description="O número será desconectado e o token armazenado será revogado localmente. Você poderá reconectar quando desejar."
        confirmLabel="Desconectar WhatsApp"
        tone="danger"
        isLoading={disconnecting}
        onConfirm={handleDisconnect}
        onCancel={() => setDisconnectOpen(false)}
      />
    </div>
  );
}
