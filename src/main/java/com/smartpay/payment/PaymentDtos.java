package com.smartpay.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class PaymentDtos {
    public record TransferRequest(
            @NotNull Long fromAccountId,
            @Email @NotBlank String recipientEmail,
            @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @Size(max = 100) String category,
            @Size(max = 255) String description,
            @NotBlank @Size(max = 100) String idempotencyKey,
            @Size(max = 50) String paymentMethod
    ) {
    }

    public record ReviewRequest(boolean approve, @Size(max = 255) String note) {
    }

    public record ReverseRequest(@Size(max = 255) String reason) {
    }
}
