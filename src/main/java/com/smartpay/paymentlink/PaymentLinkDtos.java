package com.smartpay.paymentlink;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class PaymentLinkDtos {
    public record CreatePaymentLinkRequest(
            @NotNull Long destinationAccountId,
            @DecimalMin("0.01") BigDecimal amount,
            String currency,
            @NotBlank String description
    ) {
    }

    public record PayPaymentLinkRequest(
            @NotNull Long fromAccountId,
            @NotBlank String idempotencyKey
    ) {
    }
}
