import React from "react";

const CONTROL_CLASS =
  "mt-1 block w-full rounded-md border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 focus:border-zinc-900 focus:outline-none focus:ring-1 focus:ring-zinc-900";

export function TextField({
  label,
  value,
  onChange,
  required = false,
  error,
  type = "text",
  inputMode,
  placeholder,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  required?: boolean;
  error?: string;
  type?: React.HTMLInputTypeAttribute;
  inputMode?: React.HTMLAttributes<HTMLInputElement>["inputMode"];
  placeholder?: string;
}) {
  const id = React.useId();
  const errorId = `${id}-error`;
  return (
    <label htmlFor={id} className="block text-sm text-zinc-700">
      {label} {required ? <span aria-hidden="true">*</span> : null}
      <input
        id={id}
        type={type}
        inputMode={inputMode}
        value={value}
        placeholder={placeholder}
        required={required}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? errorId : undefined}
        onChange={(event) => onChange(event.target.value)}
        className={`${CONTROL_CLASS} ${error ? "border-red-500" : ""}`}
      />
      {error ? (
        <span id={errorId} role="alert" className="mt-1 block text-xs text-red-700">
          {error}
        </span>
      ) : null}
    </label>
  );
}

export function FormErrorSummary({ message }: { message: string | null }) {
  if (!message) return null;
  return (
    <div role="alert" className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
      {message}
    </div>
  );
}

export function DataState({
  isLoading,
  error,
  empty,
  emptyMessage,
  loadingMessage,
  onRetry,
  children,
}: {
  isLoading: boolean;
  error: string | null;
  empty: boolean;
  emptyMessage: string;
  loadingMessage: string;
  onRetry?: () => void;
  children: React.ReactNode;
}) {
  if (isLoading) return <div className="p-8 text-center text-sm text-zinc-500">{loadingMessage}</div>;
  if (error) {
    return (
      <div role="alert" className="p-8 text-center text-sm text-red-700">
        <p>{error}</p>
        {onRetry ? (
          <button type="button" onClick={onRetry} className="mt-2 font-medium underline">
            Tentar novamente
          </button>
        ) : null}
      </div>
    );
  }
  if (empty) return <div className="p-8 text-center text-sm text-zinc-500">{emptyMessage}</div>;
  return <>{children}</>;
}

export function PaginationControls({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (page: number) => void;
}) {
  if (totalPages <= 1) return null;
  return (
    <div className="flex items-center justify-between border-t border-zinc-200 px-4 py-3 text-xs text-zinc-600">
      <span>Total de {totalElements} registro(s) — Página {page + 1} de {totalPages}</span>
      <div className="flex gap-2">
        <button
          type="button"
          disabled={page <= 0}
          onClick={() => onPageChange(Math.max(0, page - 1))}
          className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
        >
          Anterior
        </button>
        <button
          type="button"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
          className="rounded border border-zinc-300 px-2.5 py-1 disabled:opacity-40"
        >
          Próxima
        </button>
      </div>
    </div>
  );
}
