package br.com.financial.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record StockValidationRequest(
    @NotEmpty(message = "At least one item is required")
        List<@Valid StockValidationItemRequest> items) {}
