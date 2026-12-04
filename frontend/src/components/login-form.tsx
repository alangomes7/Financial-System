"use client";

import Link from "next/link";
import React, { useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { toast } from "react-toastify";
import {
  extractAuthErrorMessage,
  loginAdminApi,
  loginCompanyApi,
  saveSession,
} from "@/lib/auth";

export type LoginMode = "company" | "admin";

interface LoginFormProps {
  mode?: LoginMode;
}

export function LoginForm({ mode = "company" }: LoginFormProps) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const router = useRouter();
  const searchParams = useSearchParams();

  const isAdmin = mode === "admin";
  const defaultRedirect = isAdmin ? "/admin/companies" : "/";
  const nextUrl = searchParams.get("next") || defaultRedirect;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);

    if (!email.trim() || !password) {
      setErrorMessage("Por favor, preencha seu e-mail e senha.");
      return;
    }

    setSubmitting(true);
    try {
      const loginFn = isAdmin ? loginAdminApi : loginCompanyApi;
      const tokenResponse = await loginFn({ email: email.trim(), password });
      const saved = saveSession(tokenResponse);
      toast.success(`Bem-vindo, ${saved.account.displayName}!`);
      router.push(nextUrl);
      router.refresh();
    } catch (err) {
      const msg = extractAuthErrorMessage(err);
      setErrorMessage(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className="space-y-6" onSubmit={handleSubmit} noValidate>
      {errorMessage && (
        <div
          className="rounded-md bg-red-50 p-4 border border-red-200 text-sm text-red-700"
          role="alert"
        >
          {errorMessage}
        </div>
      )}

      <div>
        <label htmlFor="email" className="block text-sm font-medium text-zinc-700">
          E-mail
        </label>
        <div className="mt-1">
          <input
            id="email"
            name="email"
            type="email"
            autoComplete="email"
            required
            disabled={submitting}
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder={isAdmin ? "admin@plataforma.com.br" : "contato@empresa.com.br"}
            className="block w-full appearance-none rounded-md border border-zinc-300 px-3 py-2 placeholder-zinc-400 shadow-sm focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900 sm:text-sm disabled:bg-zinc-100"
          />
        </div>
      </div>

      <div>
        <label htmlFor="password" className="block text-sm font-medium text-zinc-700">
          Senha
        </label>
        <div className="mt-1">
          <input
            id="password"
            name="password"
            type="password"
            autoComplete="current-password"
            required
            disabled={submitting}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="••••••••"
            className="block w-full appearance-none rounded-md border border-zinc-300 px-3 py-2 placeholder-zinc-400 shadow-sm focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900 sm:text-sm disabled:bg-zinc-100"
          />
        </div>
      </div>

      <div>
        <button
          type="submit"
          disabled={submitting}
          className="flex w-full justify-center rounded-md border border-transparent bg-zinc-900 py-2.5 px-4 text-sm font-medium text-white shadow-sm hover:bg-zinc-800 focus:outline-none focus:ring-2 focus:ring-zinc-900 focus:ring-offset-2 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
        >
          {submitting
            ? "Entrando..."
            : isAdmin
              ? "Entrar como administrador"
              : "Entrar na conta da empresa"}
        </button>
      </div>

      <div className="border-t border-zinc-100 pt-4 text-center text-xs text-zinc-500">
        {isAdmin ? (
          <Link href="/login" className="font-medium text-zinc-700 hover:text-zinc-900 underline">
            Acessar painel de empresa
          </Link>
        ) : (
          <Link
            href="/admin/login"
            className="font-medium text-zinc-700 hover:text-zinc-900 underline"
          >
            Acesso de Administrador do Sistema
          </Link>
        )}
      </div>
    </form>
  );
}
