package com.smartpay.paymentlink;

import com.smartpay.auth.AppUser;
import com.smartpay.common.ApiException;
import com.smartpay.finance.Account;
import com.smartpay.finance.FinanceService;
import com.smartpay.payment.PaymentDtos;
import com.smartpay.payment.TransferService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PaymentLinkService {
    private static final char[] ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private final SecureRandom random = new SecureRandom();
    private final PaymentLinkRepository links;
    private final FinanceService financeService;
    private final TransferService transferService;
    private final String publicBaseUrl;

    public PaymentLinkService(PaymentLinkRepository links, FinanceService financeService, TransferService transferService,
                              @Value("${PUBLIC_BASE_URL:http://localhost:8080}") String publicBaseUrl) {
        this.links = links;
        this.financeService = financeService;
        this.transferService = transferService;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Transactional
    public Map<String, Object> create(AppUser owner, PaymentLinkDtos.CreatePaymentLinkRequest request) {
        Account destination = financeService.getOwnedAccount(owner, request.destinationAccountId());
        financeService.ensureActive(destination);

        PaymentLink link = new PaymentLink();
        link.setOwner(owner);
        link.setDestinationAccount(destination);
        link.setCode(uniqueCode());
        link.setAmount(request.amount());
        link.setCurrency(blankDefault(request.currency(), "INR"));
        link.setDescription(request.description());
        return view(links.save(link));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> publicView(String code) {
        PaymentLink link = getActive(code);
        Map<String, Object> row = view(link);
        row.remove("destinationAccountId");
        return row;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(AppUser owner) {
        return links.findByOwnerOrderByCreatedAtDesc(owner).stream().map(this::view).toList();
    }

    @Transactional
    public Map<String, Object> pay(AppUser payer, String code, PaymentLinkDtos.PayPaymentLinkRequest request) {
        PaymentLink link = getActive(code);
        if (link.getOwner().getId().equals(payer.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot pay your own payment link");
        }
        PaymentDtos.TransferRequest transferRequest = new PaymentDtos.TransferRequest(
                request.fromAccountId(),
                link.getOwner().getEmail(),
                link.getAmount(),
                "PAYMENT_LINK",
                link.getDescription(),
                request.idempotencyKey(),
                "SMARTPAY_LINK"
        );
        return transferService.transfer(payer, transferRequest);
    }

    public Map<String, Object> view(PaymentLink link) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", link.getId());
        row.put("code", link.getCode());
        row.put("url", publicBaseUrl + "/p/" + link.getCode());
        row.put("ownerEmail", link.getOwner().getEmail());
        row.put("destinationAccountId", link.getDestinationAccount().getId());
        row.put("amount", link.getAmount());
        row.put("currency", link.getCurrency());
        row.put("description", link.getDescription());
        row.put("status", link.getStatus());
        row.put("createdAt", link.getCreatedAt().toString());
        return row;
    }

    private PaymentLink getActive(String code) {
        PaymentLink link = links.findByCode(code)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment link not found"));
        if (!"ACTIVE".equals(link.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Payment link is not active");
        }
        return link;
    }

    private String uniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                code.append(ALPHABET[random.nextInt(ALPHABET.length)]);
            }
            if (!links.existsByCode(code.toString())) {
                return code.toString();
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, "Could not allocate a unique payment link");
    }

    private String blankDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
