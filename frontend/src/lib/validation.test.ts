import { describe, expect, it } from "vitest";
import { firstFieldError, requiredField, validEmail } from "./validation";

describe("shared form validation", () => {
  it("reports blank required fields and accepts populated values", () => {
    expect(requiredField("  ", "Nome")).toBe("Nome é obrigatório.");
    expect(requiredField("Ana", "Nome")).toBeUndefined();
  });

  it("validates optional email values", () => {
    expect(validEmail("")).toBeUndefined();
    expect(validEmail("invalid")).toBe("E-mail deve ser válido.");
    expect(validEmail("ana@example.com")).toBeUndefined();
  });

  it("returns the first visible error", () => {
    expect(firstFieldError({ name: "Nome é obrigatório.", email: "" })).toBe("Nome é obrigatório.");
    expect(firstFieldError({ name: "", email: "" })).toBeNull();
  });
});
