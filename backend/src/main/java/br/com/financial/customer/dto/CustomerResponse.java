package br.com.financial.customer.dto;

import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(
    UUID id,
    String cpf,
    String name,
    String photo,
    String whatsapp,
    CustomerAddressDto address,
    Instant createdAt,
    Instant updatedAt) {}
