package br.com.financial.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InvoiceLineBatchImportRequest(
    @NotEmpty(message = "At least one invoice line item is required")
        @Size(max = 100, message = "A batch import must not exceed 100 items")
        List<@Valid InvoiceLineImportItemRequest> items) {}
