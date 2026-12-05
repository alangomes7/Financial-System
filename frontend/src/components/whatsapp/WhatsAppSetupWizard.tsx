"use client";

import React, { useEffect, useRef, useState } from "react";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { extractAuthErrorMessage } from "@/lib/auth";
import {
  connectWhatsAppEmbeddedSignup,
  disconnectWhatsAppIntegration,
  sanitizeWhatsAppCompanyError,
  verifyWhatsAppConnection,
  WHATSAPP_UNAVAILABLE_MESSAGE,
  WhatsAppIntegration,
  WhatsAppSetupStatus,
} from "@/lib/whatsapp";
import { WhatsAppStatusBadge } from "./WhatsAppStatusBadge";

declare global {
  interface Window {
    FB?: {
      init: (params: {
        appId: string;
        autoLogAppEvents: boolean;
        xfbml: boolean;
        version: string;
      }) => void;
      login: (
        callback: (response: {
          authResponse?: { code?: string };
          status?: string;
        }) => void,
        options: {
          config_id: string;
          response_type: string;
          override_default_response_type: boolean;
          extras: Record<string, unknown>;
        },
      ) => void;
    };
    fbAsyncInit?: () => void;
  }
}

type WizardStep = 1 | 2 | 3 | 4;

interface WhatsAppSetupWizardProps {
  token: string | null;
  setupStatus: WhatsAppSetupStatus | null;
  integration: WhatsAppIntegration | null;
  initialStep?: WizardStep;
  reconnectMode?: boolean;
  onConnected: (integration: WhatsAppIntegration) => void;
  onRefresh: () => void;
  onCancelReconnect?: () => void;
  onEnterManagement?: () => void;
}

const STEP_LABELS: Array<{ step: WizardStep; title: string }> = [
  { step: 1, title: "Introdução" },
  { step: 2, title: "Autenticação Meta" },
  { step: 3, title: "Validação" },
  { step: 4, title: "Conclusão" },
];

function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const dt = new Date(iso);
  return Number.isNaN(dt.getTime()) ? iso : dt.toLocaleString("pt-BR");
}

function accountStatusLabel(status: string | null | undefined): string {
  if (!status) return "Verificada";
  switch (status.toUpperCase()) {
    case "APPROVED":
      return "Aprovada pela Meta";
    case "PENDING":
      return "Em análise pela Meta";
    case "REJECTED":
      return "Atenção necessária na Meta";
    default:
      return status;
  }
}

export function WhatsAppSetupWizard({
  token,
  setupStatus,
  integration,
  initialStep = 1,
  reconnectMode = false,
  onConnected,
  onRefresh,
  onCancelReconnect,
  onEnterManagement,
}: WhatsAppSetupWizardProps) {
  const [step, setStep] = useState<WizardStep>(initialStep);
  const [sdkReady, setSdkReady] = useState(
    () => typeof window !== "undefined" && Boolean(window.FB),
  );
  const [sdkLoadFailed, setSdkLoadFailed] = useState(false);
  const [authInProgress, setAuthInProgress] = useState(false);
  const [validating, setValidating] = useState(false);
  const [testing, setTesting] = useState(false);
  const [disconnectOpen, setDisconnectOpen] = useState(false);
  const [disconnecting, setDisconnecting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [connectedResult, setConnectedResult] = useState<WhatsAppIntegration | null>(
    integration?.connected ? integration : null,
  );

  // Store Embedded Signup postMessage session IDs in a ref so the FB.login callback
  // always reads the latest values without stale closure issues.
  const capturedSessionRef = useRef<{
    wabaId: string | null;
    phoneNumberId: string | null;
    errorMessage: string | null;
  }>({
    wabaId: null,
    phoneNumberId: null,
    errorMessage: null,
  });

  const appId = setupStatus?.embeddedSignupAppId ?? integration?.embeddedSignupAppId ?? null;
  const configId =
    setupStatus?.embeddedSignupConfigId ?? integration?.embeddedSignupConfigId ?? null;
  const graphVersion = setupStatus?.graphApiVersion || integration?.graphApiVersion || "v24.0";
  const platformConfigured = Boolean(
    setupStatus?.platformConfigured ?? integration?.platformConfigured ?? integration?.serverConfigured,
  );
  const embeddedSignupEnabled = Boolean(
    setupStatus?.embeddedSignupEnabled ??
      integration?.embeddedSignupEnabled ??
      (platformConfigured && appId && configId),
  );
  const canStartOnboarding = Boolean(token && platformConfigured && embeddedSignupEnabled && appId && configId);

  useEffect(() => {
    if (!canStartOnboarding || !appId) {
      return;
    }

    const handleSessionMessage = (event: MessageEvent) => {
      if (
        event.origin !== "https://www.facebook.com" &&
        event.origin !== "https://web.facebook.com"
      ) {
        return;
      }
      try {
        const parsed =
          typeof event.data === "string" ? JSON.parse(event.data) : event.data;
        if (parsed?.type !== "WA_EMBEDDED_SIGNUP") {
          return;
        }
        if (parsed?.event === "FINISH" || parsed?.event === "FINISH_ONLY_WABA") {
          const wabaId = parsed?.data?.waba_id ? String(parsed.data.waba_id) : null;
          const phoneNumberId = parsed?.data?.phone_number_id
            ? String(parsed.data.phone_number_id)
            : null;
          capturedSessionRef.current = {
            wabaId,
            phoneNumberId,
            errorMessage: null,
          };
        } else if (parsed?.event === "CANCEL") {
          capturedSessionRef.current = {
            wabaId: null,
            phoneNumberId: null,
            errorMessage: "O processo de autorização na Meta foi cancelado antes da conclusão.",
          };
        } else if (parsed?.event === "ERROR") {
          capturedSessionRef.current = {
            wabaId: null,
            phoneNumberId: null,
            errorMessage:
              "A Meta relatou uma falha ao selecionar sua conta WhatsApp Business. Tente novamente.",
          };
        }
      } catch {
        // Ignore unrelated postMessages
      }
    };

    window.addEventListener("message", handleSessionMessage);

    if (window.FB) {
      window.FB.init({
        appId,
        autoLogAppEvents: true,
        xfbml: false,
        version: graphVersion,
      });
    } else {
      window.fbAsyncInit = () => {
        window.FB?.init({
          appId,
          autoLogAppEvents: true,
          xfbml: false,
          version: graphVersion,
        });
        setSdkReady(true);
        setSdkLoadFailed(false);
      };
      if (!document.getElementById("facebook-jssdk")) {
        const script = document.createElement("script");
        script.id = "facebook-jssdk";
        script.src = "https://connect.facebook.net/en_US/sdk.js";
        script.async = true;
        script.defer = true;
        script.onerror = () => {
          setSdkLoadFailed(true);
        };
        document.body.appendChild(script);
      }
    }

    return () => {
      window.removeEventListener("message", handleSessionMessage);
    };
  }, [appId, canStartOnboarding, graphVersion]);

  const validateAndPersistConnection = async (payload: {
    code: string;
    businessAccountId: string;
    phoneNumberId: string;
  }) => {
    if (!token) return;
    setStep(3);
    setValidating(true);
    setErrorMessage(null);
    try {
      const updated = await connectWhatsAppEmbeddedSignup(token, payload);
      setConnectedResult(updated);
      onConnected(updated);
      toast.success("WhatsApp conectado com sucesso!");
      setStep(4);
    } catch (cause: unknown) {
      const friendly = sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause));
      setErrorMessage(friendly);
      toast.error(friendly);
    } finally {
      setValidating(false);
    }
  };

  const startMetaAuthentication = () => {
    if (!canStartOnboarding || !configId) {
      setErrorMessage(WHATSAPP_UNAVAILABLE_MESSAGE);
      return;
    }
    setStep(2);
    setErrorMessage(null);
    capturedSessionRef.current = { wabaId: null, phoneNumberId: null, errorMessage: null };

    if (sdkLoadFailed || !window.FB || !sdkReady) {
      setErrorMessage(
        "Não foi possível carregar a janela oficial de autenticação da Meta. Verifique se bloqueadores de script ou pop-ups estão ativos e tente novamente.",
      );
      return;
    }

    setAuthInProgress(true);
    window.FB.login(
      (response) => {
        setAuthInProgress(false);
        const authCode = response.authResponse?.code;
        const sessionInfo = capturedSessionRef.current;

        if (!authCode) {
          setErrorMessage(
            sessionInfo.errorMessage ||
              "A autenticação na Meta foi interrompida ou cancelada. Nenhuma alteração foi aplicada.",
          );
          return;
        }

        if (!sessionInfo.wabaId || !sessionInfo.phoneNumberId) {
          setErrorMessage(
            "A autenticação foi autorizada, mas a seleção da conta WhatsApp Business e do número comercial não foi concluída. Tente novamente selecionando um número válido.",
          );
          return;
        }

        void validateAndPersistConnection({
          code: authCode,
          businessAccountId: sessionInfo.wabaId,
          phoneNumberId: sessionInfo.phoneNumberId,
        });
      },
      {
        config_id: configId,
        response_type: "code",
        override_default_response_type: true,
        extras: {
          setup: {},
          featureType: "",
          sessionInfoVersion: "3",
        },
      },
    );
  };

  const handleTestConnection = async () => {
    if (!token) return;
    setTesting(true);
    setErrorMessage(null);
    try {
      const verified = await verifyWhatsAppConnection(token);
      setConnectedResult(verified);
      onConnected(verified);
      toast.success("Conexão validada com a Meta com sucesso.");
    } catch (cause: unknown) {
      const friendly = sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause));
      setErrorMessage(friendly);
      toast.error(friendly);
    } finally {
      setTesting(false);
    }
  };

  const handleDisconnect = async () => {
    if (!token) return;
    setDisconnecting(true);
    try {
      await disconnectWhatsAppIntegration(token);
      toast.info("WhatsApp desconectado.");
      setDisconnectOpen(false);
      setConnectedResult(null);
      setStep(1);
      onRefresh();
    } catch (cause: unknown) {
      toast.error(sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause)));
    } finally {
      setDisconnecting(false);
    }
  };

  const activeDetails = connectedResult ?? integration;

  return (
    <section
      aria-label="Assistente de configuração do WhatsApp Business"
      className="rounded-xl border border-zinc-200 bg-white p-6 shadow-xs"
    >
      {/* Progress indicator */}
      <nav aria-label="Etapas da configuração" className="mb-6 border-b border-zinc-100 pb-5">
        <ol className="grid gap-3 sm:grid-cols-4">
          {STEP_LABELS.map((item) => {
            const isCurrent = step === item.step;
            const isDone = step > item.step;
            return (
              <li
                key={item.step}
                aria-current={isCurrent ? "step" : undefined}
                className={`flex items-center gap-2.5 rounded-lg border px-3 py-2 text-xs font-medium transition-colors ${
                  isCurrent
                    ? "border-emerald-600 bg-emerald-50 text-emerald-900"
                    : isDone
                      ? "border-emerald-200 bg-emerald-50/40 text-emerald-800"
                      : "border-zinc-200 bg-zinc-50 text-zinc-500"
                }`}
              >
                <span
                  className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${
                    isCurrent
                      ? "bg-emerald-700 text-white"
                      : isDone
                        ? "bg-emerald-200 text-emerald-900"
                        : "bg-zinc-200 text-zinc-700"
                  }`}
                >
                  {isDone ? "✓" : item.step}
                </span>
                <span className="truncate">{item.title}</span>
              </li>
            );
          })}
        </ol>
      </nav>

      {/* Step 1: Introduction */}
      {step === 1 && (
        <div className="space-y-6">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="max-w-2xl space-y-2">
              <div className="inline-flex items-center gap-2 rounded-full bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-800">
                <WhatsAppIcon className="h-3.5 w-3.5" />
                Configuração guiada oficial da Meta
              </div>
              <h2 className="text-xl font-semibold text-zinc-900">
                Conecte seu WhatsApp Business
              </h2>
              <p className="text-sm leading-relaxed text-zinc-600">
                Conecte o WhatsApp Business da sua empresa para enviar documentos, comprovantes,
                avisos de pagamento e mensagens diretamente aos seus clientes.
              </p>
            </div>
            {reconnectMode && onCancelReconnect && (
              <button
                type="button"
                onClick={onCancelReconnect}
                className="rounded-md border border-zinc-300 bg-white px-3 py-2 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
              >
                Voltar ao painel
              </button>
            )}
          </div>

          {(!platformConfigured || !embeddedSignupEnabled) && (
            <div
              role="alert"
              className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm text-amber-900"
            >
              <p className="font-semibold">Conexão indisponível no momento</p>
              <p className="mt-1">{WHATSAPP_UNAVAILABLE_MESSAGE}</p>
            </div>
          )}

          <div className="grid gap-4 md:grid-cols-2">
            <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-4">
              <h3 className="text-sm font-semibold text-zinc-900">
                Benefícios da integração
              </h3>
              <ul className="mt-2.5 space-y-2 text-xs text-zinc-700">
                <li>• Envio direto de comprovantes de venda em PDF para os clientes.</li>
                <li>• Lembretes de pagamento e confirmações de recebimento em segundos.</li>
                <li>• Acompanhamento automático de entrega e leitura das mensagens.</li>
                <li>• Uso de templates aprovados pela Meta fora da janela de 24 horas.</li>
              </ul>
            </div>

            <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-4">
              <h3 className="text-sm font-semibold text-zinc-900">
                Requisitos para conectar
              </h3>
              <ul className="mt-2.5 space-y-2 text-xs text-zinc-700">
                <li>• Acesso administrativo a uma conta Meta Business (Portfólio Empresarial).</li>
                <li>• Um número de telefone comercial válido capaz de receber SMS ou ligação.</li>
                <li>• Permissão do navegador para abrir a janela de autenticação da Meta.</li>
                <li>• Nenhuma chave técnica ou token manual precisa ser digitado.</li>
              </ul>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-zinc-100 pt-4">
            <p className="text-xs text-zinc-500">
              A conexão é feita diretamente com a Meta e protegida por criptografia no servidor.
            </p>
            <button
              type="button"
              disabled={!canStartOnboarding}
              onClick={startMetaAuthentication}
              className="inline-flex items-center gap-2 rounded-lg bg-emerald-700 px-5 py-2.5 text-sm font-semibold text-white shadow-xs hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <WhatsAppIcon className="h-4 w-4" />
              {reconnectMode ? "Reconectar WhatsApp" : "Conectar WhatsApp"}
            </button>
          </div>
        </div>
      )}

      {/* Step 2: Meta Authentication */}
      {step === 2 && (
        <div className="space-y-5">
          <div>
            <h2 className="text-lg font-semibold text-zinc-900">
              Autenticação na Meta
            </h2>
            <p className="mt-1 text-sm text-zinc-600">
              Na janela oficial da Meta, faça login com sua conta comercial, selecione ou crie sua
              Conta do WhatsApp Business (WABA) e escolha o número de telefone da sua empresa.
            </p>
          </div>

          <div className="rounded-lg border border-zinc-200 bg-zinc-50 p-4 text-xs text-zinc-700">
            <p className="font-medium text-zinc-900">O que acontece nesta etapa:</p>
            <ol className="mt-2 list-inside list-decimal space-y-1">
              <li>Você autoriza a conexão com segurança diretamente na janela da Meta.</li>
              <li>Seleciona a Conta WhatsApp Business e o número comercial da empresa.</li>
              <li>O sistema recebe a autorização automaticamente e inicia a validação.</li>
            </ol>
          </div>

          {authInProgress && (
            <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
              Aguardando conclusão da autenticação na janela da Meta... Não feche esta página.
            </div>
          )}

          {errorMessage && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800"
            >
              <p className="font-semibold">Não foi possível concluir a autenticação</p>
              <p className="mt-1">{errorMessage}</p>
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-zinc-100 pt-4">
            <button
              type="button"
              disabled={authInProgress}
              onClick={() => {
                setErrorMessage(null);
                setStep(1);
              }}
              className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
            >
              Voltar
            </button>
            <button
              type="button"
              disabled={authInProgress || !canStartOnboarding}
              onClick={startMetaAuthentication}
              className="inline-flex items-center gap-2 rounded-lg bg-emerald-700 px-5 py-2 text-sm font-semibold text-white hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <WhatsAppIcon className="h-4 w-4" />
              {authInProgress ? "Aguardando Meta..." : "Abrir janela da Meta"}
            </button>
          </div>
        </div>
      )}

      {/* Step 3: Connection Validation */}
      {step === 3 && (
        <div className="space-y-5">
          <div>
            <h2 className="text-lg font-semibold text-zinc-900">
              Validando conexão com o WhatsApp
            </h2>
            <p className="mt-1 text-sm text-zinc-600">
              Estamos confirmando suas credenciais, conta comercial, número de telefone e assinatura
              de eventos junto à Meta.
            </p>
          </div>

          <ul className="divide-y divide-zinc-200 rounded-lg border border-zinc-200 bg-zinc-50 text-sm">
            {[
              "Verificação da Conta WhatsApp Business",
              "Validação do número de telefone comercial",
              "Troca segura e validação do token de acesso",
              "Ativação da assinatura de webhooks para entregas e respostas",
            ].map((label) => (
              <li key={label} className="flex items-center justify-between px-4 py-3">
                <span className="text-zinc-800">{label}</span>
                <span className="text-xs font-medium text-zinc-600">
                  {validating
                    ? "Verificando..."
                    : errorMessage
                      ? "Interrompido"
                      : "Concluído"}
                </span>
              </li>
            ))}
          </ul>

          {errorMessage && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800"
            >
              <p className="font-semibold">Falha na validação da conexão</p>
              <p className="mt-1">{errorMessage}</p>
            </div>
          )}

          {!validating && errorMessage && (
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-zinc-100 pt-4">
              <button
                type="button"
                onClick={() => {
                  setErrorMessage(null);
                  setStep(1);
                }}
                className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
              >
                Voltar ao início
              </button>
              <button
                type="button"
                disabled={!canStartOnboarding}
                onClick={startMetaAuthentication}
                className="rounded-lg bg-emerald-700 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-800 disabled:opacity-50"
              >
                Tentar conectar novamente
              </button>
            </div>
          )}
        </div>
      )}

      {/* Step 4: Completion */}
      {step === 4 && (
        <div className="space-y-6">
          <div className="flex flex-wrap items-start justify-between gap-4 rounded-lg border border-emerald-200 bg-emerald-50 p-5">
            <div className="space-y-1">
              <div className="flex items-center gap-2">
                <WhatsAppIcon className="h-5 w-5 text-emerald-700" />
                <h2 className="text-lg font-semibold text-emerald-950">
                  WhatsApp conectado com sucesso!
                </h2>
              </div>
              <p className="text-sm text-emerald-900">
                Sua empresa já pode enviar mensagens, documentos PDF, comprovantes e avisos de
                pagamento pelo WhatsApp Business.
              </p>
            </div>
            <WhatsAppStatusBadge
              kind="integration"
              status={activeDetails?.status ?? "CONNECTED"}
            />
          </div>

          <div className="grid gap-4 rounded-lg border border-zinc-200 bg-zinc-50 p-4 text-sm sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <p className="text-xs text-zinc-500">Número comercial conectado</p>
              <p className="mt-1 font-semibold text-zinc-900">
                {activeDetails?.displayPhoneNumber || activeDetails?.phoneNumberId || "—"}
              </p>
            </div>
            <div>
              <p className="text-xs text-zinc-500">Conta comercial</p>
              <p className="mt-1 font-medium text-zinc-900">
                {activeDetails?.verifiedName ||
                  activeDetails?.businessAccountName ||
                  "Conta verificada"}
              </p>
              <p className="text-xs text-zinc-500">
                {accountStatusLabel(activeDetails?.businessAccountStatus)}
              </p>
            </div>
            <div>
              <p className="text-xs text-zinc-500">Data da conexão</p>
              <p className="mt-1 text-zinc-800">{formatDateTime(activeDetails?.connectedAt)}</p>
            </div>
            <div>
              <p className="text-xs text-zinc-500">Status da integração</p>
              <p className="mt-1 font-medium text-emerald-800">
                {activeDetails?.connected ? "Conectado e pronto para uso" : "Desconectado"}
              </p>
            </div>
          </div>

          {errorMessage && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800"
            >
              {errorMessage}
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-zinc-100 pt-4">
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={testing}
                onClick={() => void handleTestConnection()}
                className="rounded-md border border-zinc-300 bg-white px-3.5 py-2 text-xs font-medium text-zinc-800 hover:bg-zinc-50 disabled:opacity-50"
              >
                {testing ? "Testando conexão..." : "Testar conexão"}
              </button>
              <button
                type="button"
                disabled={!canStartOnboarding}
                onClick={() => {
                  setErrorMessage(null);
                  setStep(1);
                }}
                className="rounded-md border border-zinc-300 bg-white px-3.5 py-2 text-xs font-medium text-zinc-800 hover:bg-zinc-50 disabled:opacity-50"
              >
                Reconectar WhatsApp
              </button>
              <button
                type="button"
                onClick={() => setDisconnectOpen(true)}
                className="rounded-md border border-red-200 bg-red-50 px-3.5 py-2 text-xs font-medium text-red-700 hover:bg-red-100"
              >
                Desconectar WhatsApp
              </button>
            </div>

            {onEnterManagement && (
              <button
                type="button"
                onClick={onEnterManagement}
                className="rounded-lg bg-zinc-900 px-4 py-2 text-xs font-semibold text-white hover:bg-zinc-800"
              >
                Ir para o painel de gerenciamento
              </button>
            )}
          </div>
        </div>
      )}

      <ConfirmDialog
        open={disconnectOpen}
        title="Desconectar WhatsApp Business"
        description="O número comercial será desconectado desta empresa e as credenciais salvas serão revogadas. Você poderá reconectar quando desejar."
        confirmLabel="Desconectar WhatsApp"
        tone="danger"
        isLoading={disconnecting}
        onConfirm={handleDisconnect}
        onCancel={() => setDisconnectOpen(false)}
      />
    </section>
  );
}
