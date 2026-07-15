package com.smartpay.finance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class FinanceDtos {
    public record CreateAccountRequest(@NotBlank String name, @NotBlank String type) {
    }

    public record StatusRequest(@NotBlank String status) {
    }

    public record TransactionRequest(
            @NotNull Long accountId,
            @NotBlank String type,
            @DecimalMin("0.01") BigDecimal amount,
            String category,
            String description,
            String paymentMethod,
            String referenceNumber
    ) {
    }
}
