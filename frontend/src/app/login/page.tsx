import { Suspense } from "react";
import { LoginForm } from "@/components/login-form";

export default function LoginPage() {
  return (
    <div className="flex min-h-[calc(100vh-4rem)] flex-col justify-center py-12 sm:px-6 lg:px-8">
      <div className="sm:mx-auto sm:w-full sm:max-w-md">
        <h2 className="mt-6 text-center text-3xl font-bold tracking-tight text-zinc-900">
          Acesse a conta da empresa
        </h2>
        <p className="mt-2 text-center text-sm text-zinc-600">
          Sistema de Gestão Financeira Corporativa
        </p>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-md">
        <div className="bg-white px-4 py-8 shadow sm:rounded-lg sm:px-10 border border-zinc-200">
          <Suspense fallback={<div className="text-center text-zinc-400 py-4">Carregando...</div>}>
            <LoginForm mode="company" />
          </Suspense>
        </div>
      </div>
    </div>
  );
}
