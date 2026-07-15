package com.smartpay.payment;

import com.smartpay.auth.AppUser;
import com.smartpay.auth.AppUserRepository;
import com.smartpay.common.ApiException;
import com.smartpay.finance.Account;
import com.smartpay.finance.AccountRepository;
import com.smartpay.finance.FinanceService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TransferService {
    private final TransferRepository transfers;
    private final AppUserRepository users;
    private final AccountRepository accounts;
    private final FinanceService financeService;
    private final OutboxEventRepository outbox;

    public TransferService(TransferRepository transfers, AppUserRepository users, AccountRepository accounts,
                           FinanceService financeService, OutboxEventRepository outbox) {
        this.transfers = transfers;
        this.users = users;
        this.accounts = accounts;
        this.financeService = financeService;
        this.outbox = outbox;
    }

    @Transactional
    public Map<String, Object> transfer(AppUser sender, PaymentDtos.TransferRequest request) {
        Transfer existing = transfers.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            return view(existing);
        }

        AppUser recipient = users.findByEmailIgnoreCase(request.recipientEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Recipient is not registered"));
        Account from = financeService.getLockedAccount(request.fromAccountId());
        if (!from.getUser().getId().equals(sender.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Source account does not belong to you");
        }
        Account to = accounts.findByUserOrderById(recipient).stream()
                .filter(account -> "ACTIVE".equals(account.getStatus()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Recipient has no active account"));

        financeService.ensureActive(from);
        financeService.ensureActive(to);
        financeService.ensureFunds(from, request.amount());

        Transfer transfer = new Transfer();
        transfer.setSender(sender);
        transfer.setRecipient(recipient);
        transfer.setFromAccount(from);
        transfer.setToAccount(to);
        transfer.setRecipientEmail(recipient.getEmail());
        transfer.setAmount(request.amount());
        transfer.setCategory(defaultValue(request.category(), "TRANSFER"));
        transfer.setDescription(defaultValue(request.description(), "P2P transfer"));
        transfer.setPaymentMethod(defaultValue(request.paymentMethod(), "WALLET"));
        transfer.setIdempotencyKey(request.idempotencyKey());
        transfer.setRiskFlagged(isRisky(request.amount(), recipient.getEmail()));

        from.debit(request.amount());
        financeService.record(from, sender, "DEBIT", request.amount(), transfer.getCategory(),
                transfer.getDescription(), transfer.getPaymentMethod(), "TRF-D-" + request.idempotencyKey());

        if (transfer.isRiskFlagged()) {
            transfer.setStatus("PENDING");
        } else {
            to.credit(request.amount());
            financeService.record(to, recipient, "CREDIT", request.amount(), transfer.getCategory(),
                    transfer.getDescription(), transfer.getPaymentMethod(), "TRF-C-" + request.idempotencyKey());
            transfer.setStatus("SUCCESS");
        }

        transfer = transfers.save(transfer);
        outbox.save(new OutboxEvent("transfer." + transfer.getStatus().toLowerCase(),
                "{\"transferId\":" + transfer.getId() + ",\"amount\":" + transfer.getAmount() + "}"));
        return view(transfer);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(AppUser user, String status, String category, String query) {
        List<Map<String, Object>> rows = transfers.findBySenderOrRecipientOrderByCreatedAtDesc(user, user).stream()
                .filter(t -> status == null || status.isBlank() || t.getStatus().equals(status))
                .filter(t -> category == null || category.isBlank() || t.getCategory().equalsIgnoreCase(category))
                .filter(t -> query == null || query.isBlank()
                        || t.getRecipientEmail().toLowerCase().contains(query.toLowerCase())
                        || t.getDescription().toLowerCase().contains(query.toLowerCase()))
                .map(this::view)
                .toList();
        return Map.of("count", rows.size(), "transfers", rows);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> pending() {
        List<Map<String, Object>> rows = transfers.findByStatusOrderByCreatedAtAsc("PENDING").stream()
                .map(this::view)
                .toList();
        return Map.of("count", rows.size(), "transfers", rows);
    }

    @Transactional
    public Map<String, Object> review(Long transferId, boolean approve, String note) {
        Transfer transfer = transfers.findById(transferId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Transfer not found"));
        if (!"PENDING".equals(transfer.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only pending transfers can be reviewed");
        }
        Account from = financeService.getLockedAccount(transfer.getFromAccount().getId());
        Account to = financeService.getLockedAccount(transfer.getToAccount().getId());
        transfer.setReviewNote(note);
        if (approve) {
            to.credit(transfer.getAmount());
            financeService.record(to, transfer.getRecipient(), "CREDIT", transfer.getAmount(), transfer.getCategory(),
                    transfer.getDescription(), transfer.getPaymentMethod(), "TRF-APP-" + transfer.getId());
            transfer.setStatus("SUCCESS");
        } else {
            from.credit(transfer.getAmount());
            financeService.record(from, transfer.getSender(), "CREDIT", transfer.getAmount(), "REVERSAL",
                    "Rejected transfer refund", "SYSTEM", "TRF-REJ-" + transfer.getId());
            transfer.setStatus("FAILED");
        }
        outbox.save(new OutboxEvent("transfer.reviewed", "{\"transferId\":" + transfer.getId() + "}"));
        return view(transfer);
    }

    @Transactional
    public Map<String, Object> reverse(Long transferId, String reason) {
        Transfer transfer = transfers.findById(transferId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Transfer not found"));
        if (!"SUCCESS".equals(transfer.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only successful transfers can be reversed");
        }
        Account from = financeService.getLockedAccount(transfer.getFromAccount().getId());
        Account to = financeService.getLockedAccount(transfer.getToAccount().getId());
        financeService.ensureFunds(to, transfer.getAmount());
        to.debit(transfer.getAmount());
        from.credit(transfer.getAmount());
        transfer.setStatus("REVERSED");
        transfer.setReviewNote(reason);
        financeService.record(to, transfer.getRecipient(), "DEBIT", transfer.getAmount(), "REVERSAL",
                reason, "SYSTEM", "TRF-REV-D-" + transfer.getId());
        financeService.record(from, transfer.getSender(), "CREDIT", transfer.getAmount(), "REVERSAL",
                reason, "SYSTEM", "TRF-REV-C-" + transfer.getId());
        outbox.save(new OutboxEvent("transfer.reversed", "{\"transferId\":" + transfer.getId() + "}"));
        return view(transfer);
    }

    public long pendingCount() {
        return transfers.countByStatus("PENDING");
    }

    public long failedCount() {
        return transfers.countByStatus("FAILED");
    }

    public Map<String, Object> view(Transfer transfer) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", transfer.getId());
        row.put("fromAccountId", transfer.getFromAccount().getId());
        row.put("toAccountId", transfer.getToAccount() == null ? "" : transfer.getToAccount().getId());
        row.put("senderEmail", transfer.getSender().getEmail());
        row.put("recipientEmail", transfer.getRecipientEmail());
        row.put("amount", transfer.getAmount());
        row.put("category", transfer.getCategory());
        row.put("description", transfer.getDescription());
        row.put("paymentMethod", transfer.getPaymentMethod());
        row.put("status", transfer.getStatus());
        row.put("riskFlagged", transfer.isRiskFlagged());
        row.put("idempotencyKey", transfer.getIdempotencyKey());
        row.put("reviewNote", transfer.getReviewNote() == null ? "" : transfer.getReviewNote());
        row.put("createdAt", transfer.getCreatedAt().toString());
        return row;
    }

    private boolean isRisky(BigDecimal amount, String recipientEmail) {
        return amount.compareTo(new BigDecimal("50000")) > 0 || recipientEmail.contains("risk");
    }

    private String defaultValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
