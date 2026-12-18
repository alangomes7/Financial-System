package br.com.financial.reservation.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReservationItemResponse(
    UUID id, UUID productId, String productName, Integer quantity, BigDecimal unitPrice) {}
