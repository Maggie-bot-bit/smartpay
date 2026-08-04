package com.smartpay.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpay.auth.AppUser;
import com.smartpay.auth.AppUserRepository;
import com.smartpay.common.ApiException;
import com.smartpay.finance.Account;
import com.smartpay.finance.AccountRepository;
import com.smartpay.finance.FinanceService;
import com.smartpay.kyc.KycRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final KycRepository kyc;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final BigDecimal unverifiedKycLimit;
    private final BigDecimal riskThreshold;

    public TransferService(TransferRepository transfers, AppUserRepository users, AccountRepository accounts,
                           FinanceService financeService, OutboxEventRepository outbox, KycRepository kyc,
                           ObjectMapper objectMapper, PlatformTransactionManager transactionManager,
                           @Value("${app.transfer.kyc-unverified-limit}") BigDecimal unverifiedKycLimit,
                           @Value("${app.transfer.risk-threshold}") BigDecimal riskThreshold) {
        this.transfers = transfers;
        this.users = users;
        this.accounts = accounts;
        this.financeService = financeService;
        this.outbox = outbox;
        this.kyc = kyc;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.unverifiedKycLimit = unverifiedKycLimit;
        this.riskThreshold = riskThreshold;
    }

    /**
     * Runs the transfer in a programmatic transaction so a concurrent request with the same
     * idempotency key (which fails the unique constraint on commit) can be resolved to the
     * already-persisted transfer instead of surfacing a 500.
     */
    public Map<String, Object> transfer(AppUser sender, PaymentDtos.TransferRequest request) {
        try {
            return transactionTemplate.execute(status -> doTransfer(sender, request));
        } catch (DataIntegrityViolationException ex) {
            Map<String, Object> existing = transactionTemplate.execute(status ->
                    transfers.findByIdempotencyKey(request.idempotencyKey()).map(this::view).orElse(null));
            if (existing != null) {
                return existing;
            }
            throw ex;
        }
    }

    private Map<String, Object> doTransfer(AppUser sender, PaymentDtos.TransferRequest request) {
        Transfer existing = transfers.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            return view(existing);
        }

        AppUser recipient = users.findByEmailIgnoreCase(request.recipientEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Recipient is not registered"));
        if (recipient.getId().equals(sender.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot transfer to your own account");
        }
        enforceKycLimit(sender, request.amount());

        // Fetch only the ID here; loading the entity before locking it would leave a
        // stale copy in the persistence context and break the optimistic version check.
        Long toAccountId = accounts.findActiveAccountIdsByUser(recipient).stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Recipient has no active account"));

        Account[] locked = lockPair(request.fromAccountId(), toAccountId);
        Account from = locked[0];
        Account to = locked[1];
        if (!from.getUser().getId().equals(sender.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Source account does not belong to you");
        }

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

        transfer = transfers.saveAndFlush(transfer);
        saveOutboxEvent("transfer." + transfer.getStatus().toLowerCase(),
                Map.of("transferId", transfer.getId(), "amount", transfer.getAmount()));
        return view(transfer);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(AppUser user, String status, String category, String query,
                                    int page, int size) {
        Page<Transfer> result = transfers.search(user,
                normalize(status),
                normalize(category) == null ? null : category.toUpperCase(),
                query == null || query.isBlank() ? null : "%" + query.toLowerCase() + "%",
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100)));
        List<Map<String, Object>> rows = result.getContent().stream().map(this::view).toList();
        return Map.of(
                "count", result.getTotalElements(),
                "transfers", rows,
                "page", result.getNumber(),
                "size", result.getSize(),
                "totalPages", result.getTotalPages()
        );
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
        Account[] locked = lockPair(transfer.getFromAccount().getId(), transfer.getToAccount().getId());
        Account from = locked[0];
        Account to = locked[1];
        transfer.setReviewNote(note);
        if (approve) {
            financeService.ensureActive(to);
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
        saveOutboxEvent("transfer.reviewed", Map.of("transferId", transfer.getId(), "approved", approve));
        return view(transfer);
    }

    @Transactional
    public Map<String, Object> reverse(Long transferId, String reason) {
        Transfer transfer = transfers.findById(transferId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Transfer not found"));
        if (!"SUCCESS".equals(transfer.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only successful transfers can be reversed");
        }
        Account[] locked = lockPair(transfer.getFromAccount().getId(), transfer.getToAccount().getId());
        Account from = locked[0];
        Account to = locked[1];
        financeService.ensureFunds(to, transfer.getAmount());
        to.debit(transfer.getAmount());
        from.credit(transfer.getAmount());
        transfer.setStatus("REVERSED");
        transfer.setReviewNote(reason);
        financeService.record(to, transfer.getRecipient(), "DEBIT", transfer.getAmount(), "REVERSAL",
                reason, "SYSTEM", "TRF-REV-D-" + transfer.getId());
        financeService.record(from, transfer.getSender(), "CREDIT", transfer.getAmount(), "REVERSAL",
                reason, "SYSTEM", "TRF-REV-C-" + transfer.getId());
        saveOutboxEvent("transfer.reversed", Map.of("transferId", transfer.getId()));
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

    /**
     * Acquires pessimistic locks on both accounts in ascending ID order to prevent deadlocks
     * between concurrent transfers/reviews/reversals touching the same account pair.
     * Returns accounts in the (first, second) order the caller asked for.
     */
    private Account[] lockPair(Long firstId, Long secondId) {
        if (firstId.equals(secondId)) {
            Account account = financeService.getLockedAccount(firstId);
            return new Account[]{account, account};
        }
        if (firstId < secondId) {
            Account first = financeService.getLockedAccount(firstId);
            Account second = financeService.getLockedAccount(secondId);
            return new Account[]{first, second};
        }
        Account second = financeService.getLockedAccount(secondId);
        Account first = financeService.getLockedAccount(firstId);
        return new Account[]{first, second};
    }

    private void enforceKycLimit(AppUser sender, BigDecimal amount) {
        if (amount.compareTo(unverifiedKycLimit) <= 0) {
            return;
        }
        boolean verified = kyc.findByUser(sender)
                .map(profile -> "VERIFIED".equals(profile.getStatus()))
                .orElse(false);
        if (!verified) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Complete KYC verification to transfer more than " + unverifiedKycLimit.toPlainString());
        }
    }

    private void saveOutboxEvent(String eventType, Map<String, Object> payload) {
        try {
            outbox.save(new OutboxEvent(eventType, objectMapper.writeValueAsString(payload)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox payload", ex);
        }
    }

    private boolean isRisky(BigDecimal amount, String recipientEmail) {
        return amount.compareTo(riskThreshold) > 0 || recipientEmail.contains("risk");
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String defaultValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
