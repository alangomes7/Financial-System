"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { ProtectedRoute } from "@/components/protected-route";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import {
  AdminWhatsAppPlatformStatus,
  fetchAdminWhatsAppPlatformStatus,
} from "@/lib/admin-whatsapp";
import { extractAuthErrorMessage } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";

function maskedLabel(configured: boolean, status?: string): string {
  if (configured) return "Configurado";
  if (status === "INVALID_FORMAT") return "Formato inválido";
  return "Não configurado";
}

function maskedBadgeClass(configured: boolean, status?: string): string {
  if (configured) {
    return "border border-emerald-200 bg-emerald-50 text-emerald-800";
  }
  if (status === "INVALID_FORMAT") {
    return "border border-red-200 bg-red-50 text-red-700";
  }
  return "border border-amber-200 bg-amber-50 text-amber-800";
}

function DiagnosticCard({
  title,
  configured,
  status,
  detail,
}: {
  title: string;
  configured: boolean;
  status?: string;
  detail: string;
}) {
  return (
    <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-4">
      <div className="flex items-start justify-between gap-2">
        <h3 className="text-sm font-semibold text-zinc-900">{title}</h3>
        <span
          className={`shrink-0 rounded-full px-2.5 py-0.5 text-xs font-medium ${maskedBadgeClass(configured, status)}`}
        >
          {maskedLabel(configured, status)}
        </span>
      </div>
      <p className="mt-2 text-xs text-zinc-600">{detail}</p>
    </div>
  );
}

export default function AdminWhatsAppSettingsPage() {
  const { token } = useAuth();
  const [status, setStatus] = useState<AdminWhatsAppPlatformStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [refreshTick, setRefreshTick] = useState(0);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    fetchAdminWhatsAppPlatformStatus(token)
      .then((data) => {
        if (cancelled) return;
        setStatus(data);
        setError(null);
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(extractAuthErrorMessage(cause));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [token, refreshTick]);

  const missingRequirements = status?.requirements.filter((req) => !req.configured) ?? [];

  return (
    <ProtectedRoute requiredAccountType="SYSTEM_ADMINISTRATOR">
      <main id="main-content" className="mx-auto w-full max-w-5xl flex-1 space-y-6 px-4 py-8 sm:px-6">
        <header className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-200 pb-5">
          <div>
            <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-zinc-500">
              <Link href="/admin/companies" className="hover:text-zinc-900">
                Configurações da Plataforma
              </Link>
              <span>/</span>
              <span className="text-zinc-800">Provedor WhatsApp</span>
            </div>
            <h1 className="mt-1 text-2xl font-semibold text-zinc-900">
              Configuração do Provedor WhatsApp (Meta)
            </h1>
            <p className="mt-1 text-sm text-zinc-600">
              Diagnóstico de infraestrutura para o onboarding de empresas via Meta Embedded Signup
              e WhatsApp Cloud API.
            </p>
          </div>
          <button
            type="button"
            disabled={loading}
            onClick={() => {
              setLoading(true);
              setRefreshTick((t) => t + 1);
            }}
            className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
          >
            {loading ? "Atualizando..." : "Atualizar diagnóstico"}
          </button>
        </header>

        {error && (
          <div
            role="alert"
            className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800"
          >
            {error}
          </div>
        )}

        {loading && !status ? (
          <section className="rounded-xl border border-zinc-200 bg-white p-6 text-sm text-zinc-500 shadow-xs">
            Carregando diagnóstico da infraestrutura WhatsApp...
          </section>
        ) : status ? (
          <>
            {/* Readiness Banner */}
            <section
              className={`rounded-xl border p-5 shadow-xs ${
                status.platformReady
                  ? "border-emerald-200 bg-emerald-50"
                  : "border-amber-300 bg-amber-50"
              }`}
            >
              <div className="flex flex-wrap items-center justify-between gap-4">
                <div className="flex items-start gap-3">
                  <span
                    className={`mt-0.5 flex h-9 w-9 items-center justify-center rounded-full ${
                      status.platformReady
                        ? "bg-emerald-100 text-emerald-800"
                        : "bg-amber-100 text-amber-800"
                    }`}
                  >
                    <WhatsAppIcon className="h-5 w-5" />
                  </span>
                  <div>
                    <h2 className="text-base font-semibold text-zinc-900">
                      {status.platformReady
                        ? "Infraestrutura WhatsApp pronta para onboarding de empresas"
                        : "Configuração da infraestrutura Meta incompleta"}
                    </h2>
                    <p className="mt-0.5 text-sm text-zinc-700">
                      {status.platformReady
                        ? "As empresas já conseguem conectar suas contas WhatsApp Business pelo painel."
                        : `Existem ${missingRequirements.length} requisito(s) pendente(s). Enquanto não forem configurados, as empresas verão uma mensagem de indisponibilidade temporária.`}
                    </p>
                  </div>
                </div>
                <div className="rounded-lg border border-zinc-200 bg-white px-4 py-2 text-right">
                  <p className="text-xs text-zinc-500">Empresas conectadas</p>
                  <p className="text-lg font-semibold text-zinc-900">
                    {status.connectedCompaniesCount}
                  </p>
                </div>
              </div>
            </section>

            {/* Core Status Cards */}
            <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
              <h2 className="text-base font-semibold text-zinc-900">
                Status dos componentes da plataforma
              </h2>
              <p className="mt-0.5 text-xs text-zinc-500">
                Indicadores mascarados — valores secretos nunca são expostos ao navegador.
              </p>

              <div className="mt-4 grid gap-4 md:grid-cols-2 lg:grid-cols-3">
                <DiagnosticCard
                  title="Aplicativo Meta"
                  configured={status.metaAppIdConfigured && status.metaAppSecretConfigured}
                  detail={`App ID: ${maskedLabel(status.metaAppIdConfigured)} · App Secret: ${maskedLabel(status.metaAppSecretConfigured)}`}
                />
                <DiagnosticCard
                  title="Meta Embedded Signup"
                  configured={status.embeddedSignupEnabled}
                  detail={`Config ID: ${maskedLabel(status.embeddedSignupConfigIdConfigured)} · Fluxo assistido no painel das empresas.`}
                />
                <DiagnosticCard
                  title="Configuração de Webhook"
                  configured={status.webhookConfigured}
                  detail={`Verify Token: ${maskedLabel(status.webhookVerifyTokenConfigured)} · Callback: ${status.webhookCallbackPath}`}
                />
                <DiagnosticCard
                  title="Criptografia de Tokens"
                  configured={status.tokenEncryptionConfigured}
                  status={status.tokenEncryptionStatus}
                  detail="Chave AES-256-GCM usada para cifrar tokens de acesso das empresas."
                />
                <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="text-sm font-semibold text-zinc-900">
                      Versão da Meta API
                    </h3>
                    <span className="rounded-full border border-zinc-200 bg-white px-2.5 py-0.5 font-mono text-xs font-medium text-zinc-800">
                      {status.graphApiVersion}
                    </span>
                  </div>
                  <p className="mt-2 text-xs text-zinc-600">
                    Versão da Meta Graph API utilizada nas chamadas de onboarding e mensageria.
                  </p>
                </div>
              </div>
            </section>

            {/* Detailed Requirements Checklist */}
            <section className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs">
              <h2 className="text-base font-semibold text-zinc-900">
                Requisitos de infraestrutura
              </h2>
              <p className="mt-0.5 text-xs text-zinc-500">
                Os segredos e chaves devem ser definidos no ambiente de implantação do servidor ou
                gerenciador de segredos.
              </p>

              <div className="mt-4 overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-zinc-200 text-xs uppercase text-zinc-500">
                    <tr>
                      <th className="py-2 pr-4">Requisito</th>
                      <th className="py-2 pr-4">Variável / Chave</th>
                      <th className="py-2 pr-4">Status</th>
                      <th className="py-2">Descrição</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-zinc-100">
                    {status.requirements.map((req) => (
                      <tr key={req.key}>
                        <td className="py-3 pr-4 font-medium text-zinc-900">{req.label}</td>
                        <td className="py-3 pr-4 font-mono text-xs text-zinc-700">
                          {req.envVarName}
                        </td>
                        <td className="py-3 pr-4">
                          <span
                            className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${maskedBadgeClass(req.configured, req.status)}`}
                          >
                            {maskedLabel(req.configured, req.status)}
                          </span>
                        </td>
                        <td className="py-3 text-xs text-zinc-600">{req.description}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          </>
        ) : null}
      </main>
    </ProtectedRoute>
  );
}
