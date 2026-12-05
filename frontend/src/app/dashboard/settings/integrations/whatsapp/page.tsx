"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { WhatsAppConnectionCard } from "@/components/whatsapp/WhatsAppConnectionCard";
import { WhatsAppMessageDialog } from "@/components/whatsapp/WhatsAppMessageDialog";
import { WhatsAppMessageHistory } from "@/components/whatsapp/WhatsAppMessageHistory";
import { WhatsAppSetupWizard } from "@/components/whatsapp/WhatsAppSetupWizard";
import { extractAuthErrorMessage } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";
import { Customer, fetchCustomers } from "@/lib/customers";
import {
  deleteWhatsAppTemplate,
  fetchWhatsAppIntegration,
  fetchWhatsAppSetupStatus,
  fetchWhatsAppTemplates,
  sanitizeWhatsAppCompanyError,
  upsertWhatsAppTemplate,
  WhatsAppIntegration,
  WhatsAppSetupStatus,
  WhatsAppTemplate,
  WhatsAppTemplateStatus,
} from "@/lib/whatsapp";

function templateBadgeClass(status: WhatsAppTemplateStatus): string {
  switch (status) {
    case "APPROVED":
      return "bg-emerald-50 text-emerald-700 border border-emerald-200";
    case "REJECTED":
      return "bg-red-50 text-red-700 border border-red-200";
    case "PAUSED":
      return "bg-amber-50 text-amber-800 border border-amber-200";
    default:
      return "bg-zinc-100 text-zinc-700 border border-zinc-200";
  }
}

export default function WhatsAppIntegrationPage() {
  const { token } = useAuth();
  const [setupStatus, setSetupStatus] = useState<WhatsAppSetupStatus | null>(null);
  const [integration, setIntegration] = useState<WhatsAppIntegration | null>(null);
  const [loadingIntegration, setLoadingIntegration] = useState(true);
  const [wizardMode, setWizardMode] = useState<"auto" | "reconnect" | "manage">("auto");
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [templates, setTemplates] = useState<WhatsAppTemplate[]>([]);
  const [historyRefreshKey, setHistoryRefreshKey] = useState(0);
  const [reloadTick, setReloadTick] = useState(0);
  const [composerOpen, setComposerOpen] = useState(false);

  const [tplName, setTplName] = useState("");
  const [tplLang, setTplLang] = useState("pt_BR");
  const [tplCategory, setTplCategory] = useState("UTILITY");
  const [tplStatus, setTplStatus] = useState<WhatsAppTemplateStatus>("PENDING");
  const [tplPreview, setTplPreview] = useState("");
  const [savingTpl, setSavingTpl] = useState(false);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    Promise.all([
      fetchWhatsAppSetupStatus(token),
      fetchWhatsAppIntegration(token),
      fetchCustomers(token, { active: true, page: 0, size: 100 }),
      fetchWhatsAppTemplates(token),
    ])
      .then(([status, integ, custPage, tplList]) => {
        if (cancelled) return;
        setSetupStatus(status);
        setIntegration(integ);
        setCustomers(custPage.content);
        setTemplates(tplList);
        setLoadingIntegration(false);
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
        setLoadingIntegration(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, reloadTick]);

  const triggerReload = () => {
    setLoadingIntegration(true);
    setReloadTick((t) => t + 1);
  };

  const handleWizardConnected = (updated: WhatsAppIntegration) => {
    setIntegration(updated);
    setSetupStatus((curr) =>
      curr
        ? {
            ...curr,
            companyConnected: updated.connected,
            connectionStatus: updated.connected ? "CONNECTED" : "DISCONNECTED",
            displayPhoneNumber: updated.displayPhoneNumber,
            verifiedName: updated.verifiedName,
            businessAccountId: updated.businessAccountId,
            businessAccountName: updated.businessAccountName ?? null,
            businessAccountStatus: updated.businessAccountStatus ?? null,
            webhookSubscribed: Boolean(updated.webhookSubscribed),
            connectedAt: updated.connectedAt,
            lastVerifiedAt: updated.lastVerifiedAt ?? null,
            capabilities: {
              ...curr.capabilities,
              textMessages: updated.connected,
              pdfDocuments: updated.connected,
              images: updated.connected,
              approvedTemplates:
                updated.connected && curr.capabilities.approvedTemplateCount > 0,
            },
          }
        : curr,
    );
  };

  const handleSaveTemplate = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!token || !tplName.trim()) return;
    setSavingTpl(true);
    try {
      await upsertWhatsAppTemplate(token, {
        templateName: tplName.trim(),
        languageCode: tplLang.trim(),
        category: tplCategory,
        status: tplStatus,
        bodyPreview: tplPreview.trim() || null,
      });
      setTplName("");
      setTplPreview("");
      setTemplates(await fetchWhatsAppTemplates(token));
      toast.success("Template salvo.");
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setSavingTpl(false);
    }
  };

  const handleDeleteTemplate = async (id: string) => {
    if (!token) return;
    try {
      await deleteWhatsAppTemplate(token, id);
      setTemplates((curr) => curr.filter((t) => t.id !== id));
      toast.info("Template removido.");
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    }
  };

  const approvedTemplates = templates.filter((t) => t.status === "APPROVED");
  const isConnected = Boolean(integration?.connected);
  const showWizard =
    !loadingIntegration && (!isConnected || wizardMode === "reconnect");

  return (
    <ProtectedRoute requiredAccountType="COMPANY">
      <main id="main-content" className="mx-auto w-full max-w-5xl flex-1 space-y-6 px-4 py-8 sm:px-6">
        <header className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-200 pb-5">
          <div>
            <Link
              href="/settings"
              className="text-sm text-zinc-500 hover:text-zinc-900"
            >
              ← Configurações · Integrações
            </Link>
            <h1 className="mt-1 text-2xl font-semibold text-zinc-900">
              WhatsApp Business
            </h1>
            <p className="mt-1 text-sm text-zinc-600">
              Gerencie a conexão oficial do WhatsApp da sua empresa, envie comprovantes e
              acompanhe entregas em tempo real.
            </p>
          </div>
          <button
            type="button"
            disabled={!isConnected}
            onClick={() => setComposerOpen(true)}
            className="inline-flex items-center gap-2 rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white shadow-xs hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <WhatsAppIcon className="h-4 w-4" />
            Enviar mensagem
          </button>
        </header>

        {showWizard ? (
          <WhatsAppSetupWizard
            token={token}
            setupStatus={setupStatus}
            integration={integration}
            initialStep={1}
            reconnectMode={wizardMode === "reconnect"}
            onConnected={handleWizardConnected}
            onRefresh={() => {
              setWizardMode("auto");
              triggerReload();
            }}
            onCancelReconnect={
              isConnected ? () => setWizardMode("manage") : undefined
            }
            onEnterManagement={() => {
              setWizardMode("manage");
              triggerReload();
            }}
          />
        ) : (
          <WhatsAppConnectionCard
            token={token}
            integration={integration}
            setupStatus={setupStatus}
            loading={loadingIntegration}
            customers={customers}
            approvedTemplates={approvedTemplates}
            onIntegrationChanged={handleWizardConnected}
            onRefresh={() => {
              setWizardMode("auto");
              triggerReload();
            }}
            onStartReconnect={() => setWizardMode("reconnect")}
            onTemplatesSynced={setTemplates}
            onTestSent={() => setHistoryRefreshKey((k) => k + 1)}
          />
        )}

        <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-base font-semibold text-zinc-900">
                Templates Meta (fora da janela de 24h)
              </h2>
              <p className="text-xs text-zinc-500">
                Mensagens iniciadas pela empresa fora da janela de atendimento de 24h exigem
                template com status <strong>APPROVED</strong> pela Meta.
              </p>
            </div>
          </div>

          {templates.length === 0 ? (
            <p className="mb-4 text-xs text-zinc-500">
              Nenhum template cadastrado ainda. Sincronize com a Meta após conectar ou cadastre
              para referência local.
            </p>
          ) : (
            <ul className="mb-5 divide-y divide-zinc-200 rounded-lg border border-zinc-200">
              {templates.map((tpl) => (
                <li
                  key={tpl.id}
                  className="flex flex-wrap items-center justify-between gap-3 px-3 py-2.5 text-xs"
                >
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-semibold text-zinc-900">
                        {tpl.templateName}
                      </span>
                      <span className="text-zinc-500">({tpl.languageCode})</span>
                      <span
                        className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${templateBadgeClass(tpl.status)}`}
                      >
                        {tpl.status}
                      </span>
                      <span className="text-zinc-500">{tpl.category}</span>
                    </div>
                    {tpl.bodyPreview && (
                      <p className="mt-1 text-zinc-600">{tpl.bodyPreview}</p>
                    )}
                  </div>
                  <button
                    type="button"
                    onClick={() => void handleDeleteTemplate(tpl.id)}
                    className="rounded border border-red-200 px-2.5 py-1 text-xs font-medium text-red-700 hover:bg-red-50"
                  >
                    Remover
                  </button>
                </li>
              ))}
            </ul>
          )}

          <form
            onSubmit={handleSaveTemplate}
            className="grid gap-3 rounded-lg border border-zinc-200 bg-zinc-50 p-4 sm:grid-cols-4"
          >
            <label className="text-xs font-medium text-zinc-700">
              Nome do template *
              <input
                required
                value={tplName}
                onChange={(e) => setTplName(e.target.value)}
                placeholder="lembrete_pagamento"
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-sm text-zinc-900"
              />
            </label>
            <label className="text-xs font-medium text-zinc-700">
              Idioma *
              <input
                required
                value={tplLang}
                onChange={(e) => setTplLang(e.target.value)}
                placeholder="pt_BR"
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-sm text-zinc-900"
              />
            </label>
            <label className="text-xs font-medium text-zinc-700">
              Categoria
              <select
                value={tplCategory}
                onChange={(e) => setTplCategory(e.target.value)}
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-sm text-zinc-900"
              >
                <option value="UTILITY">UTILITY</option>
                <option value="MARKETING">MARKETING</option>
                <option value="AUTHENTICATION">AUTHENTICATION</option>
              </select>
            </label>
            <label className="text-xs font-medium text-zinc-700">
              Status Meta
              <select
                value={tplStatus}
                onChange={(e) =>
                  setTplStatus(e.target.value as WhatsAppTemplateStatus)
                }
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-sm text-zinc-900"
              >
                <option value="PENDING">PENDING</option>
                <option value="APPROVED">APPROVED</option>
                <option value="PAUSED">PAUSED</option>
                <option value="REJECTED">REJECTED</option>
              </select>
            </label>
            <label className="text-xs font-medium text-zinc-700 sm:col-span-3">
              Pré-visualização do corpo (opcional)
              <input
                value={tplPreview}
                onChange={(e) => setTplPreview(e.target.value)}
                placeholder="Olá {{1}}, segue o lembrete da parcela {{2}}."
                className="mt-1 block w-full rounded-md border border-zinc-300 bg-white px-2.5 py-1.5 text-sm text-zinc-900"
              />
            </label>
            <div className="flex items-end justify-end">
              <button
                type="submit"
                disabled={savingTpl}
                className="w-full rounded-md bg-zinc-900 px-3 py-2 text-xs font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
              >
                {savingTpl ? "Salvando..." : "Salvar template"}
              </button>
            </div>
          </form>
        </section>

        <WhatsAppMessageHistory token={token} refreshKey={historyRefreshKey} />

        <WhatsAppMessageDialog
          open={composerOpen}
          token={token}
          customers={customers}
          onClose={() => setComposerOpen(false)}
          onSent={() => setHistoryRefreshKey((k) => k + 1)}
        />
      </main>
    </ProtectedRoute>
  );
}
