"use client";

import React, { useCallback, useEffect, useState } from "react";
import { toast } from "react-toastify";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ProtectedRoute } from "@/components/protected-route";
import {
  activateAdminCompany,
  AdminCompany,
  createAdminCompany,
  deactivateAdminCompany,
  fetchAdminCompanies,
  resetAdminCompanyPassword,
  updateAdminCompany,
} from "@/lib/admin-companies";
import { extractAuthErrorMessage } from "@/lib/auth";
import { useAuth } from "@/lib/auth-context";

type StatusFilter = "ALL" | "ACTIVE" | "INACTIVE";

interface CompanyFormState {
  legalName: string;
  displayName: string;
  currency: string;
  timezone: string;
  contactEmail: string;
  contactPhone: string;
  contactAddress: string;
  loginEmail: string;
  password: string;
}

const EMPTY_FORM: CompanyFormState = {
  legalName: "",
  displayName: "",
  currency: "BRL",
  timezone: "America/Sao_Paulo",
  contactEmail: "",
  contactPhone: "",
  contactAddress: "",
  loginEmail: "",
  password: "",
};

export default function AdminCompaniesPage() {
  const { token } = useAuth();

  const [companies, setCompanies] = useState<AdminCompany[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<StatusFilter>("ALL");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [showForm, setShowForm] = useState(false);
  const [editingCompany, setEditingCompany] = useState<AdminCompany | null>(null);
  const [formState, setFormState] = useState<CompanyFormState>(EMPTY_FORM);
  const [submittingForm, setSubmittingForm] = useState(false);

  const [statusTarget, setStatusTarget] = useState<AdminCompany | null>(null);
  const [togglingStatus, setTogglingStatus] = useState(false);

  const [passwordTarget, setPasswordTarget] = useState<AdminCompany | null>(null);
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [resettingPassword, setResettingPassword] = useState(false);

  const [refreshTick, setRefreshTick] = useState(0);

  const reloadCompanies = useCallback(() => {
    setLoading(true);
    setError(null);
    setRefreshTick((tick) => tick + 1);
  }, []);

  useEffect(() => {
    if (!token) return;
    let active = true;
    const activeFilter =
      statusFilter === "ALL" ? undefined : statusFilter === "ACTIVE";
    fetchAdminCompanies(token, {
      search: appliedSearch || undefined,
      active: activeFilter,
      page,
      size: 10,
    })
      .then((response) => {
        if (!active) return;
        setCompanies(response.content);
        setTotalElements(response.totalElements);
        setTotalPages(response.totalPages);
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
  }, [token, appliedSearch, statusFilter, page, refreshTick]);

  const openCreateModal = () => {
    setEditingCompany(null);
    setFormState(EMPTY_FORM);
    setShowForm(true);
  };

  const openEditModal = (company: AdminCompany) => {
    setEditingCompany(company);
    setFormState({
      legalName: company.legalName,
      displayName: company.displayName,
      currency: company.currency,
      timezone: company.timezone,
      contactEmail: company.contactEmail ?? "",
      contactPhone: company.contactPhone ?? "",
      contactAddress: company.contactAddress ?? "",
      loginEmail: company.loginEmail ?? "",
      password: "",
    });
    setShowForm(true);
  };

  const handleSaveCompany = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;

    if (!editingCompany && formState.password.length < 12) {
      toast.error("A senha inicial da empresa deve conter pelo menos 12 caracteres.");
      return;
    }

    setSubmittingForm(true);
    try {
      if (editingCompany) {
        await updateAdminCompany(token, editingCompany.id, {
          legalName: formState.legalName.trim(),
          displayName: formState.displayName.trim(),
          currency: formState.currency.trim().toUpperCase(),
          timezone: formState.timezone.trim(),
          contactEmail: formState.contactEmail.trim() || null,
          contactPhone: formState.contactPhone.trim() || null,
          contactAddress: formState.contactAddress.trim() || null,
          loginEmail: formState.loginEmail.trim(),
        });
        toast.success("Empresa atualizada com sucesso.");
      } else {
        await createAdminCompany(token, {
          legalName: formState.legalName.trim(),
          displayName: formState.displayName.trim(),
          currency: formState.currency.trim().toUpperCase(),
          timezone: formState.timezone.trim(),
          contactEmail: formState.contactEmail.trim() || null,
          contactPhone: formState.contactPhone.trim() || null,
          contactAddress: formState.contactAddress.trim() || null,
          loginEmail: formState.loginEmail.trim(),
          password: formState.password,
        });
        toast.success("Empresa cadastrada com sucesso.");
      }
      setShowForm(false);
      setEditingCompany(null);
      reloadCompanies();
    } catch (err) {
      toast.error(extractAuthErrorMessage(err));
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleConfirmStatusToggle = async () => {
    if (!token || !statusTarget) return;
    setTogglingStatus(true);
    try {
      if (statusTarget.active) {
        await deactivateAdminCompany(token, statusTarget.id);
        toast.success("Empresa desativada. Sessões ativas foram revogadas.");
      } else {
        await activateAdminCompany(token, statusTarget.id);
        toast.success("Empresa reativada com sucesso.");
      }
      setStatusTarget(null);
      reloadCompanies();
    } catch (err) {
      toast.error(extractAuthErrorMessage(err));
    } finally {
      setTogglingStatus(false);
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token || !passwordTarget) return;
    if (newPassword.length < 12) {
      toast.error("A nova senha deve conter pelo menos 12 caracteres.");
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error("As senhas informadas não conferem.");
      return;
    }
    setResettingPassword(true);
    try {
      await resetAdminCompanyPassword(token, passwordTarget.id, newPassword);
      toast.success("Senha redefinida com sucesso. Sessões anteriores foram revogadas.");
      setPasswordTarget(null);
      setNewPassword("");
      setConfirmPassword("");
    } catch (err) {
      toast.error(extractAuthErrorMessage(err));
    } finally {
      setResettingPassword(false);
    }
  };

  return (
    <ProtectedRoute requiredAccountType="SYSTEM_ADMINISTRATOR">
      <main id="main-content" className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <p className="text-sm text-zinc-500">Administração da plataforma</p>
            <h1 className="text-2xl font-semibold text-zinc-900">Empresas</h1>
            <p className="mt-1 text-sm text-zinc-600">
              Gerencie o cadastro, ativação e acesso das empresas na plataforma.
            </p>
          </div>
          <button
            type="button"
            onClick={openCreateModal}
            className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-zinc-800"
          >
            Nova empresa
          </button>
        </div>

        <section className="mt-6 rounded-lg border border-zinc-200 bg-white p-4 shadow-sm">
          <form
            className="flex flex-wrap items-end gap-3"
            onSubmit={(e) => {
              e.preventDefault();
              setPage(0);
              setAppliedSearch(search);
            }}
          >
            <div className="flex-1 min-w-52">
              <label htmlFor="company-search" className="block text-xs font-medium text-zinc-700">
                Buscar por nome
              </label>
              <input
                id="company-search"
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Razão social ou nome fantasia"
                className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
              />
            </div>

            <div>
              <label htmlFor="company-status" className="block text-xs font-medium text-zinc-700">
                Status
              </label>
              <select
                id="company-status"
                value={statusFilter}
                onChange={(e) => {
                  setPage(0);
                  setStatusFilter(e.target.value as StatusFilter);
                }}
                className="mt-1 block rounded-md border border-zinc-300 px-3 py-1.5 text-sm bg-white"
              >
                <option value="ALL">Todas</option>
                <option value="ACTIVE">Ativas</option>
                <option value="INACTIVE">Inativas</option>
              </select>
            </div>

            <button
              type="submit"
              className="rounded-md border border-zinc-300 bg-white px-4 py-1.5 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
            >
              Filtrar
            </button>
          </form>
        </section>

        {error && (
          <div
            role="alert"
            className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700"
          >
            {error}
          </div>
        )}

        <section className="mt-6 overflow-hidden rounded-lg border border-zinc-200 bg-white shadow-sm">
          {loading ? (
            <p className="p-6 text-sm text-zinc-500">Carregando empresas...</p>
          ) : companies.length === 0 ? (
            <p className="p-6 text-sm text-zinc-500">Nenhuma empresa cadastrada.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="bg-zinc-50 text-xs uppercase text-zinc-500">
                  <tr>
                    <th className="px-4 py-3">Empresa</th>
                    <th className="px-4 py-3">E-mail de acesso</th>
                    <th className="px-4 py-3">Moeda / Fuso</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-100">
                  {companies.map((company) => (
                    <tr key={company.id}>
                      <td className="px-4 py-3">
                        <div className="font-medium text-zinc-900">{company.displayName}</div>
                        <div className="text-xs text-zinc-500">{company.legalName}</div>
                      </td>
                      <td className="px-4 py-3 text-zinc-700">{company.loginEmail || "—"}</td>
                      <td className="px-4 py-3 text-xs text-zinc-600">
                        {company.currency} · {company.timezone}
                      </td>
                      <td className="px-4 py-3">
                        <span
                          className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                            company.active
                              ? "bg-emerald-50 text-emerald-700 border border-emerald-200"
                              : "bg-zinc-100 text-zinc-600 border border-zinc-200"
                          }`}
                        >
                          {company.active ? "Ativa" : "Inativa"}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() => openEditModal(company)}
                            className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
                          >
                            Editar
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setPasswordTarget(company);
                              setNewPassword("");
                              setConfirmPassword("");
                            }}
                            className="rounded border border-zinc-300 px-2.5 py-1 text-xs font-medium text-zinc-700 hover:bg-zinc-50"
                          >
                            Redefinir senha
                          </button>
                          <button
                            type="button"
                            onClick={() => setStatusTarget(company)}
                            className={`rounded border px-2.5 py-1 text-xs font-medium ${
                              company.active
                                ? "border-red-300 text-red-700 hover:bg-red-50"
                                : "border-emerald-300 text-emerald-700 hover:bg-emerald-50"
                            }`}
                          >
                            {company.active ? "Desativar" : "Ativar"}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {totalPages > 1 && (
            <div className="flex items-center justify-between border-t border-zinc-200 px-4 py-3 text-xs text-zinc-600">
              <span>
                Total: {totalElements} empresas (página {page + 1} de {totalPages})
              </span>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="rounded border border-zinc-300 px-3 py-1 disabled:opacity-50"
                >
                  Anterior
                </button>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((p) => p + 1)}
                  className="rounded border border-zinc-300 px-3 py-1 disabled:opacity-50"
                >
                  Próxima
                </button>
              </div>
            </div>
          )}
        </section>

        {showForm && (
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
            <div
              role="dialog"
              aria-modal="true"
              aria-labelledby="company-form-title"
              className="w-full max-w-xl rounded-lg bg-white p-6 shadow-xl border border-zinc-200 max-h-[90vh] overflow-y-auto"
            >
              <h2 id="company-form-title" className="text-lg font-semibold text-zinc-900">
                {editingCompany ? "Editar empresa" : "Cadastrar nova empresa"}
              </h2>
              <form className="mt-4 space-y-4" onSubmit={handleSaveCompany}>
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                  <div>
                    <label
                      htmlFor="comp-legalName"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      Razão social *
                    </label>
                    <input
                      id="comp-legalName"
                      required
                      value={formState.legalName}
                      onChange={(e) => setFormState({ ...formState, legalName: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="comp-displayName"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      Nome fantasia *
                    </label>
                    <input
                      id="comp-displayName"
                      required
                      value={formState.displayName}
                      onChange={(e) => setFormState({ ...formState, displayName: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="comp-loginEmail"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      E-mail de acesso *
                    </label>
                    <input
                      id="comp-loginEmail"
                      type="email"
                      required
                      value={formState.loginEmail}
                      onChange={(e) => setFormState({ ...formState, loginEmail: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  {!editingCompany && (
                    <div>
                      <label
                        htmlFor="comp-password"
                        className="block text-xs font-medium text-zinc-700"
                      >
                        Senha inicial (mín. 12 caracteres) *
                      </label>
                      <input
                        id="comp-password"
                        type="password"
                        required
                        minLength={12}
                        value={formState.password}
                        onChange={(e) => setFormState({ ...formState, password: e.target.value })}
                        className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                      />
                    </div>
                  )}
                  <div>
                    <label
                      htmlFor="comp-currency"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      Moeda (ISO 4217) *
                    </label>
                    <input
                      id="comp-currency"
                      required
                      maxLength={3}
                      value={formState.currency}
                      onChange={(e) => setFormState({ ...formState, currency: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="comp-timezone"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      Fuso horário (IANA) *
                    </label>
                    <input
                      id="comp-timezone"
                      required
                      value={formState.timezone}
                      onChange={(e) => setFormState({ ...formState, timezone: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="comp-contactEmail"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      E-mail de contato
                    </label>
                    <input
                      id="comp-contactEmail"
                      type="email"
                      value={formState.contactEmail}
                      onChange={(e) => setFormState({ ...formState, contactEmail: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="comp-contactPhone"
                      className="block text-xs font-medium text-zinc-700"
                    >
                      Telefone
                    </label>
                    <input
                      id="comp-contactPhone"
                      value={formState.contactPhone}
                      onChange={(e) => setFormState({ ...formState, contactPhone: e.target.value })}
                      className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                    />
                  </div>
                </div>
                <div>
                  <label
                    htmlFor="comp-contactAddress"
                    className="block text-xs font-medium text-zinc-700"
                  >
                    Endereço comercial
                  </label>
                  <input
                    id="comp-contactAddress"
                    value={formState.contactAddress}
                    onChange={(e) => setFormState({ ...formState, contactAddress: e.target.value })}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                  />
                </div>
                <div className="flex justify-end gap-2 pt-2">
                  <button
                    type="button"
                    disabled={submittingForm}
                    onClick={() => setShowForm(false)}
                    className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700 hover:bg-zinc-50"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={submittingForm}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                  >
                    {submittingForm ? "Salvando..." : "Salvar empresa"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        {passwordTarget && (
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
            <div
              role="dialog"
              aria-modal="true"
              aria-labelledby="reset-password-title"
              className="w-full max-w-md rounded-lg bg-white p-6 shadow-xl border border-zinc-200"
            >
              <h2 id="reset-password-title" className="text-lg font-semibold text-zinc-900">
                Redefinir senha — {passwordTarget.displayName}
              </h2>
              <p className="mt-1 text-xs text-zinc-500">
                As sessões ativas desta empresa serão encerradas imediatamente.
              </p>
              <form className="mt-4 space-y-4" onSubmit={handleResetPassword}>
                <div>
                  <label htmlFor="reset-pwd" className="block text-xs font-medium text-zinc-700">
                    Nova senha (mínimo 12 caracteres) *
                  </label>
                  <input
                    id="reset-pwd"
                    type="password"
                    required
                    minLength={12}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                  />
                </div>
                <div>
                  <label
                    htmlFor="reset-pwd-confirm"
                    className="block text-xs font-medium text-zinc-700"
                  >
                    Confirmar nova senha *
                  </label>
                  <input
                    id="reset-pwd-confirm"
                    type="password"
                    required
                    minLength={12}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    className="mt-1 block w-full rounded-md border border-zinc-300 px-3 py-1.5 text-sm"
                  />
                </div>
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    disabled={resettingPassword}
                    onClick={() => setPasswordTarget(null)}
                    className="rounded-md border border-zinc-300 bg-white px-4 py-2 text-sm font-medium text-zinc-700"
                  >
                    Cancelar
                  </button>
                  <button
                    type="submit"
                    disabled={resettingPassword}
                    className="rounded-md bg-zinc-900 px-4 py-2 text-sm font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                  >
                    {resettingPassword ? "Redefinindo..." : "Confirmar nova senha"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        <ConfirmDialog
          open={Boolean(statusTarget)}
          title={statusTarget?.active ? "Desativar empresa" : "Ativar empresa"}
          description={
            statusTarget?.active
              ? `Deseja desativar "${statusTarget.displayName}"? O acesso da empresa será bloqueado e todas as sessões ativas serão revogadas.`
              : `Deseja reativar "${statusTarget?.displayName}" para permitir novos acessos?`
          }
          confirmLabel={statusTarget?.active ? "Desativar empresa" : "Ativar empresa"}
          tone={statusTarget?.active ? "danger" : "default"}
          isLoading={togglingStatus}
          onConfirm={handleConfirmStatusToggle}
          onCancel={() => setStatusTarget(null)}
        />
      </main>
    </ProtectedRoute>
  );
}
