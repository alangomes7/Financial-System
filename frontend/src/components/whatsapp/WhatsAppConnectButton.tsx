"use client";

import React, { useEffect, useRef, useState } from "react";
import { toast } from "react-toastify";
import { WhatsAppIcon } from "@/components/whatsapp-icon";
import { extractAuthErrorMessage } from "@/lib/auth";
import {
  connectWhatsAppEmbeddedSignup,
  sanitizeWhatsAppCompanyError,
  WHATSAPP_UNAVAILABLE_MESSAGE,
  WhatsAppIntegration,
} from "@/lib/whatsapp";

interface WhatsAppConnectButtonProps {
  token: string | null;
  integration: WhatsAppIntegration | null;
  onConnected: (integration: WhatsAppIntegration) => void;
  reconnect?: boolean;
}

export function WhatsAppConnectButton({
  token,
  integration,
  onConnected,
  reconnect = false,
}: WhatsAppConnectButtonProps) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sdkReady, setSdkReady] = useState(
    () => typeof window !== "undefined" && Boolean(window.FB),
  );
  const capturedSessionRef = useRef<{ wabaId: string | null; phoneNumberId: string | null }>({
    wabaId: null,
    phoneNumberId: null,
  });

  const appId = integration?.embeddedSignupAppId ?? null;
  const configId = integration?.embeddedSignupConfigId ?? null;
  const graphVersion = integration?.graphApiVersion || "v24.0";
  const platformConfigured = Boolean(
    integration?.platformConfigured ?? integration?.serverConfigured,
  );
  const browserSdkConfigured = Boolean(platformConfigured && appId && configId);

  useEffect(() => {
    if (!browserSdkConfigured || !appId) {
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
        if (parsed?.type === "WA_EMBEDDED_SIGNUP" && parsed?.event === "FINISH") {
          const wabaId = parsed?.data?.waba_id ? String(parsed.data.waba_id) : null;
          const phoneNumberId = parsed?.data?.phone_number_id
            ? String(parsed.data.phone_number_id)
            : null;
          if (wabaId && phoneNumberId) {
            capturedSessionRef.current = { wabaId, phoneNumberId };
          }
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
      };
      if (!document.getElementById("facebook-jssdk")) {
        const script = document.createElement("script");
        script.id = "facebook-jssdk";
        script.src = "https://connect.facebook.net/en_US/sdk.js";
        script.async = true;
        script.defer = true;
        document.body.appendChild(script);
      }
    }

    return () => {
      window.removeEventListener("message", handleSessionMessage);
    };
  }, [appId, browserSdkConfigured, graphVersion]);

  const completeSignup = async (payload: {
    code: string;
    businessAccountId: string;
    phoneNumberId: string;
  }) => {
    if (!token) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await connectWhatsAppEmbeddedSignup(token, payload);
      toast.success("WhatsApp conectado com sucesso!");
      onConnected(updated);
    } catch (cause: unknown) {
      const msg = sanitizeWhatsAppCompanyError(extractAuthErrorMessage(cause));
      setError(msg);
      toast.error(msg);
    } finally {
      setBusy(false);
    }
  };

  const launchMetaEmbeddedSignup = () => {
    if (!browserSdkConfigured || !configId) {
      setError(WHATSAPP_UNAVAILABLE_MESSAGE);
      return;
    }
    if (!window.FB || !sdkReady) {
      setError(
        "A janela oficial da Meta ainda não está pronta. Verifique se há bloqueio de pop-ups e tente novamente.",
      );
      return;
    }
    setError(null);
    setBusy(true);
    capturedSessionRef.current = { wabaId: null, phoneNumberId: null };
    window.FB.login(
      (response) => {
        const authCode = response.authResponse?.code;
        const { wabaId, phoneNumberId } = capturedSessionRef.current;
        if (!authCode || !wabaId || !phoneNumberId) {
          setBusy(false);
          setError(
            "A autenticação com a Meta não foi concluída. Selecione sua conta WhatsApp Business e número comercial para continuar.",
          );
          return;
        }
        void completeSignup({
          code: authCode,
          businessAccountId: wabaId,
          phoneNumberId,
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

  return (
    <div className="space-y-3">
      <button
        type="button"
        disabled={busy || !token || !browserSdkConfigured}
        onClick={launchMetaEmbeddedSignup}
        className="inline-flex items-center gap-2 rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white shadow-xs hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-50"
      >
        <WhatsAppIcon className="h-4 w-4" />
        {busy
          ? "Conectando..."
          : reconnect
            ? "Reconectar WhatsApp"
            : "Conectar WhatsApp"}
      </button>

      {!browserSdkConfigured && (
        <div
          role="alert"
          className="rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900"
        >
          {WHATSAPP_UNAVAILABLE_MESSAGE}
        </div>
      )}

      {error && (
        <p role="alert" className="text-xs text-red-700">
          {error}
        </p>
      )}
    </div>
  );
}
