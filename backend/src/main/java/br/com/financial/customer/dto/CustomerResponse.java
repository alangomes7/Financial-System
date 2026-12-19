package br.com.financial.customer.dto;

import br.com.financial.customer.entity.CustomerType;
import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(
    UUID id,
    String cpf,
    CustomerType customerType,
    String documentNumber,
    String name,
    String photo,
    String whatsapp,
    CustomerAddressDto address,
    boolean active,
    Instant deletedAt,
    boolean hasHistoricalRecords,
    Instant createdAt,
    Instant updatedAt) {}
