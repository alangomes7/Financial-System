export type FieldErrors = Record<string, string>;

export function requiredField(value: string | null | undefined, label: string): string | undefined {
  return value?.trim() ? undefined : `${label} é obrigatório.`;
}

export function validEmail(value: string | null | undefined, label = "E-mail"): string | undefined {
  if (!value?.trim()) return undefined;
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim())
    ? undefined
    : `${label} deve ser válido.`;
}

export function firstFieldError(errors: FieldErrors): string | null {
  return Object.values(errors).find(Boolean) ?? null;
}
