package com.smartpay.finance;

import com.smartpay.auth.AppUser;
import com.smartpay.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class FinanceService {
    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public FinanceService(AccountRepository accounts, TransactionRepository transactions) {
        this.accounts = accounts;
        this.transactions = transactions;
    }

    @Transactional
    public Account createDefaultWallet(AppUser user) {
        Account account = new Account();
        account.setUser(user);
        account.setName("Primary Wallet");
        account.setType("WALLET");
        account.credit(new BigDecimal("25000.00"));
        account = accounts.save(account);
        record(account, user, "CREDIT", new BigDecimal("25000.00"), "OPENING_BALANCE",
                "Demo opening balance", "SYSTEM", "OPEN-" + user.getId());
        return account;
    }

    @Transactional
    public Map<String, Object> createAccount(AppUser user, FinanceDtos.CreateAccountRequest request) {
        Account account = new Account();
        account.setUser(user);
        account.setName(request.name());
        account.setType(request.type());
        account = accounts.save(account);
        return accountView(account);
    }

    private static final java.util.Set<String> ALLOWED_STATUSES = java.util.Set.of("ACTIVE", "FROZEN", "CLOSED");

    @Transactional
    public Map<String, Object> updateStatus(AppUser user, Long accountId, String status) {
        String normalized = status == null ? "" : status.toUpperCase();
        if (!ALLOWED_STATUSES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status must be one of ACTIVE, FROZEN, CLOSED");
        }
        Account account = getOwnedAccount(user, accountId);
        if ("CLOSED".equals(account.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Closed accounts cannot be reopened");
        }
        if ("CLOSED".equals(normalized) && account.getBalance().compareTo(BigDecimal.ZERO) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Transfer out the remaining balance before closing the account");
        }
        account.setStatus(normalized);
        return accountView(account);
    }

    @Transactional
    public Map<String, Object> addTransaction(AppUser user, FinanceDtos.TransactionRequest request) {
        Account account = getOwnedAccount(user, request.accountId());
        ensureActive(account);
        String type = request.type().toUpperCase();
        if ("DEBIT".equals(type)) {
            ensureFunds(account, request.amount());
            account.debit(request.amount());
        } else if ("CREDIT".equals(type)) {
            account.credit(request.amount());
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "type must be CREDIT or DEBIT");
        }
        TransactionRecord tx = record(account, user, type, request.amount(),
                blankDefault(request.category(), "GENERAL"), request.description(), request.paymentMethod(),
                blankDefault(request.referenceNumber(), "TX-" + System.nanoTime()));
        return txView(tx);
    }

    public Map<String, Object> dashboard(AppUser user) {
        List<Account> userAccounts = accounts.findByUserOrderById(user);
        List<TransactionRecord> recent = transactions.findTop20ByUserOrderByCreatedAtDesc(user);
        BigDecimal totalBalance = userAccounts.stream()
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of(
                "totalBalance", totalBalance,
                "accountCount", userAccounts.size(),
                "transactionCount", transactions.countByUser(user),
                "accounts", userAccounts.stream().map(this::accountView).toList(),
                "recentTransactions", recent.stream().map(this::txView).toList()
        );
    }

    public Account getOwnedAccount(AppUser user, Long accountId) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found"));
        if (!account.getUser().getId().equals(user.getId()) && !"ADMIN".equals(user.getRole())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Account does not belong to the current user");
        }
        return account;
    }

    public Account getLockedAccount(Long accountId) {
        return accounts.findWithLockById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    public void ensureActive(Account account) {
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Account is not active");
        }
    }

    public void ensureFunds(Account account, BigDecimal amount) {
        if (account.getBalance().compareTo(amount) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Insufficient funds");
        }
    }

    public TransactionRecord record(Account account, AppUser user, String type, BigDecimal amount, String category,
                                    String description, String paymentMethod, String referenceNumber) {
        TransactionRecord tx = new TransactionRecord();
        tx.setAccount(account);
        tx.setUser(user);
        tx.setType(type);
        tx.setAmount(amount);
        tx.setCategory(category);
        tx.setDescription(description);
        tx.setPaymentMethod(paymentMethod);
        tx.setReferenceNumber(referenceNumber);
        return transactions.save(tx);
    }

    public Map<String, Object> monthlySummary(AppUser user) {
        Instant since = Instant.now().minus(30, ChronoUnit.DAYS);
        List<TransactionRecord> txs = transactions.findByUserAndCreatedAtAfter(user, since);
        BigDecimal income = sum(txs, "CREDIT");
        BigDecimal expense = sum(txs, "DEBIT");
        BigDecimal net = income.subtract(expense);
        BigDecimal savingsRate = income.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : net.multiply(new BigDecimal("100")).divide(income, 2, java.math.RoundingMode.HALF_UP);
        return Map.of("totalIncome", income, "totalExpense", expense, "netCashflow", net, "savingsRate", savingsRate);
    }

    public List<Map<String, Object>> categoryBreakdown(AppUser user) {
        return transactions.expenseByCategory(user).stream()
                .map(row -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("category", row[0]);
                    item.put("amount", row[1]);
                    return item;
                })
                .toList();
    }

    public Map<String, Object> accountView(Account account) {
        return Map.of(
                "id", account.getId(),
                "name", account.getName(),
                "type", account.getType(),
                "status", account.getStatus(),
                "balance", account.getBalance(),
                "createdAt", account.getCreatedAt().toString()
        );
    }

    public Map<String, Object> txView(TransactionRecord tx) {
        return Map.of(
                "id", tx.getId(),
                "accountId", tx.getAccount().getId(),
                "type", tx.getType(),
                "amount", tx.getAmount(),
                "category", tx.getCategory(),
                "description", tx.getDescription() == null ? "" : tx.getDescription(),
                "paymentMethod", tx.getPaymentMethod() == null ? "" : tx.getPaymentMethod(),
                "referenceNumber", tx.getReferenceNumber() == null ? "" : tx.getReferenceNumber(),
                "createdAt", tx.getCreatedAt().toString()
        );
    }

    private BigDecimal sum(List<TransactionRecord> txs, String type) {
        return txs.stream()
                .filter(tx -> type.equals(tx.getType()))
                .map(TransactionRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String blankDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
