package com.smartpay.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class PaymentDtos {
    public record TransferRequest(
            @NotNull Long fromAccountId,
            @Email @NotBlank String recipientEmail,
            @DecimalMin("0.01") BigDecimal amount,
            String category,
            String description,
            @NotBlank String idempotencyKey,
            String paymentMethod
    ) {
    }

    public record ReviewRequest(boolean approve, String note) {
    }

    public record ReverseRequest(String reason) {
    }
}
