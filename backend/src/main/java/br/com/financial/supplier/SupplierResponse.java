package br.com.financial.supplier;

import java.time.LocalDateTime;
import java.util.UUID;

public record SupplierResponse(
    UUID id,
    String legalName,
    String tradeName,
    String taxDocument,
    String contactName,
    String email,
    String phone,
    String cep,
    String street,
    String addressNumber,
    String complement,
    String neighborhood,
    String city,
    String state,
    String bankName,
    String bankBranch,
    String bankAccount,
    String pixKey,
    String preferredPaymentMethod,
    Integer defaultPaymentTermDays,
    String notes,
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {}
