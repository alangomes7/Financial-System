package br.com.financial.payment;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CashAccountRequest(
    @NotBlank(message = "Cash account name is required")
        @Size(max = 120, message = "Name must not exceed 120 characters")
        String name,
    @NotNull(message = "Channel type is required") CashAccountType channelType,
    @Size(max = 120, message = "Bank name must not exceed 120 characters") String bankName,
    @Size(max = 30, message = "Branch number must not exceed 30 characters") String branchNumber,
    @Size(max = 50, message = "Account number must not exceed 50 characters") String accountNumber,
    @Size(max = 255, message = "PIX key must not exceed 255 characters") String pixKey,
    @Digits(
            integer = 17,
            fraction = 2,
            message = "Opening balance must have at most 2 decimal places")
        BigDecimal openingBalance) {}
