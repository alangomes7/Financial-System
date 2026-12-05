"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { toast } from "react-toastify";
import { ProtectedRoute } from "@/components/protected-route";
import { extractAuthErrorMessage } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";
import { fetchCompanySettings, updateCompanySettings } from "@/lib/company";

export default function CompanySettingsPage() {
  const { token } = useAuth();
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [legalName, setLegalName] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [currency, setCurrency] = useState("BRL");
  const [timezone, setTimezone] = useState("America/Sao_Paulo");
  const [contactEmail, setContactEmail] = useState("");
  const [contactPhone, setContactPhone] = useState("");
  const [contactAddress, setContactAddress] = useState("");

  useEffect(() => {
    if (!token) return;
    let active = true;
    fetchCompanySettings(token)
      .then((data) => {
        if (!active) return;
        setLegalName(data.legalName);
        setDisplayName(data.displayName);
        setCurrency(data.currency);
        setTimezone(data.timezone);
        setContactEmail(data.contactEmail ?? "");
        setContactPhone(data.contactPhone ?? "");
        setContactAddress(data.contactAddress ?? "");
        setError(null);
      })
      .catch((err) => {
        if (active) setError(extractAuthErrorMessage(err));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [token]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setSaving(true);
    setError(null);
    try {
      const updated = await updateCompanySettings(token, {
        legalName: legalName.trim(),
        displayName: displayName.trim(),
        currency: currency.trim().toUpperCase(),
        timezone: timezone.trim(),
        contactEmail: contactEmail.trim() || null,
        contactPhone: contactPhone.trim() || null,
        contactAddress: contactAddress.trim() || null,
      });
      setLegalName(updated.legalName);
      setDisplayName(updated.displayName);
      setCurrency(updated.currency);
      setTimezone(updated.timezone);
      setContactEmail(updated.contactEmail ?? "");
      setContactPhone(updated.contactPhone ?? "");
      setContactAddress(updated.contactAddress ?? "");
      toast.success("Configurações da empresa atualizadas.");
    } catch (err) {
      const msg = extractAuthErrorMessage(err);
      setError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  return (
    <ProtectedRoute requiredAccountType="COMPANY">
      <main id="main-content" className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
        <div>
          <p className="text-sm text-zinc-500">Perfil corporativo</p>
          <h1 className="text-2xl font-semibold text-zinc-900">Configurações da empresa</h1>
          <p className="mt-1 text-sm text-zinc-600">
            Estes dados identificam sua empresa em relatórios, notificações e comprovantes de venda.
          </p>
        </div>

        {error && (
          <div
            role="alert"
            className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700"
          >
            {error}
          </div>
        )}

        <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-6 shadow-sm">
          {loading ? (
            <p className="text-sm text-zinc-500">Carregando dados da empresa...</p>
          ) : (
            <form className="space-y-4" onSubmit={handleSubmit}>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="settings-legalName" className="block text-xs font-medium text-zinc-700">
                    Razão social *
                  </label>
                  <input
                    id="settings-legalName"
                    required
                    value={legalName}
                    onChange={(e) => setLegalName(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="settings-displayName" className="block text-xs font-medium text-zinc-700">
                    Nome fantasia *
                  </label>
                  <input
                    id="settings-displayName"
                    required
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="settings-currency" className="block text-xs font-medium text-zinc-700">
                    Moeda padrão (ISO 4217) *
                  </label>
                  <input
                    id="settings-currency"
                    required
                    maxLength={3}
                    value={currency}
                    onChange={(e) => setCurrency(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="settings-timezone" className="block text-xs font-medium text-zinc-700">
                    Fuso horário (IANA) *
                  </label>
                  <input
                    id="settings-timezone"
                    required
                    value={timezone}
                    onChange={(e) => setTimezone(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="settings-contactEmail" className="block text-xs font-medium text-zinc-700">
                    E-mail de contato
                  </label>
                  <input
                    id="settings-contactEmail"
                    type="email"
                    value={contactEmail}
                    onChange={(e) => setContactEmail(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label htmlFor="settings-contactPhone" className="block text-xs font-medium text-zinc-700">
                    Telefone de contato
                  </label>
                  <input
                    id="settings-contactPhone"
                    value={contactPhone}
                    onChange={(e) => setContactPhone(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                  />
                </div>
              </div>

              <div>
                <label htmlFor="settings-contactAddress" className="block text-xs font-medium text-zinc-700">
                  Endereço comercial
                </label>
                <input
                  id="settings-contactAddress"
                  value={contactAddress}
                  onChange={(e) => setContactAddress(e.target.value)}
                  className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-2 text-sm"
                />
              </div>

              <div className="flex justify-end pt-2">
                <button
                  type="submit"
                  disabled={saving}
                  className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-zinc-800 disabled:opacity-50"
                >
                  {saving ? "Salvando..." : "Salvar configurações"}
                </button>
              </div>
            </form>
          )}
        </section>

        <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <h2 className="text-base font-semibold text-zinc-900">Integrações</h2>
              <p className="mt-1 text-sm text-zinc-600">
                Conecte o WhatsApp Business oficial da sua empresa via Meta Cloud API.
              </p>
            </div>
            <Link
              href="/dashboard/settings/integrations/whatsapp"
              className="rounded-md border border-emerald-600 bg-emerald-50 px-4 py-2 text-sm font-medium text-emerald-800 hover:bg-emerald-100"
            >
              Configurar WhatsApp
            </Link>
          </div>
        </section>
      </main>
    </ProtectedRoute>
  );
}
