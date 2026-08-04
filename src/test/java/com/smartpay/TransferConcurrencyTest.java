package com.smartpay;

import com.smartpay.auth.AppUser;
import com.smartpay.auth.AppUserRepository;
import com.smartpay.common.ApiException;
import com.smartpay.finance.AccountRepository;
import com.smartpay.finance.FinanceService;
import com.smartpay.payment.PaymentDtos;
import com.smartpay.payment.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hammers the transfer engine with real threads to prove the concurrency guarantees:
 * no double-spend on duplicate idempotency keys, no deadlocks on opposing transfers,
 * and no overdrafts under parallel spending.
 */
@SpringBootTest
@TestPropertySource(properties = {
        // LOCK_TIMEOUT raised because these tests intentionally queue many threads
        // on the same row locks; H2's 1s default is too short for the serialized queue.
        "spring.datasource.url=jdbc:h2:mem:smartpay_concurrency_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=30000",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class TransferConcurrencyTest {

    @Autowired
    private TransferService transferService;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private FinanceService financeService;

    @Test
    void duplicateIdempotencyKeySubmittedConcurrentlyMovesMoneyExactlyOnce() throws Exception {
        AppUser sender = newUserWithWallet("conc-idem-sender");
        AppUser receiver = newUserWithWallet("conc-idem-receiver");
        long fromAccountId = accountIdOf(sender);
        String sharedKey = UUID.randomUUID().toString();

        int threads = 8;
        List<Map<String, Object>> results = runInParallel(threads, () ->
                transferService.transfer(sender, new PaymentDtos.TransferRequest(
                        fromAccountId, receiver.getEmail(), new BigDecimal("750.00"),
                        "TRANSFER", "Race test", sharedKey, "WALLET")));

        long distinctTransferIds = results.stream()
                .map(result -> result.get("id"))
                .distinct()
                .count();
        assertThat(distinctTransferIds).isEqualTo(1);
        assertThat(balanceOf(sender)).isEqualByComparingTo("24250.00");
        assertThat(balanceOf(receiver)).isEqualByComparingTo("25750.00");
    }

    @Test
    void opposingTransfersBetweenTwoAccountsDoNotDeadlock() throws Exception {
        AppUser alice = newUserWithWallet("conc-alice");
        AppUser bob = newUserWithWallet("conc-bob");
        long aliceAccount = accountIdOf(alice);
        long bobAccount = accountIdOf(bob);

        // Without deterministic lock ordering, A->B and B->A grabbing locks in
        // opposite order deadlocks. Repeat to make the race likely to occur.
        for (int round = 0; round < 15; round++) {
            List<Map<String, Object>> results = runInParallel(2, List.of(
                    () -> transferService.transfer(alice, new PaymentDtos.TransferRequest(
                            aliceAccount, bob.getEmail(), new BigDecimal("10.00"),
                            "TRANSFER", "A to B", UUID.randomUUID().toString(), "WALLET")),
                    () -> transferService.transfer(bob, new PaymentDtos.TransferRequest(
                            bobAccount, alice.getEmail(), new BigDecimal("10.00"),
                            "TRANSFER", "B to A", UUID.randomUUID().toString(), "WALLET"))));
            assertThat(results).hasSize(2);
        }

        // Symmetric flows: every rupee that left one wallet arrived in the other.
        assertThat(balanceOf(alice).add(balanceOf(bob))).isEqualByComparingTo("50000.00");
    }

    @Test
    void parallelSpendingNeverOverdrawsTheAccount() throws Exception {
        AppUser spender = newUserWithWallet("conc-spender");
        AppUser shop = newUserWithWallet("conc-shop");
        long spenderAccount = accountIdOf(spender);

        // 10 threads each try to spend 5,000 from a 25,000 balance: exactly 5 can win.
        int threads = 10;
        AtomicInteger rejected = new AtomicInteger();
        List<Map<String, Object>> successes = runInParallel(threads, () -> {
            try {
                return transferService.transfer(spender, new PaymentDtos.TransferRequest(
                        spenderAccount, shop.getEmail(), new BigDecimal("5000.00"),
                        "TRANSFER", "Drain race", UUID.randomUUID().toString(), "WALLET"));
            } catch (ApiException ex) {
                rejected.incrementAndGet();
                return null;
            }
        });

        long succeeded = successes.stream().filter(java.util.Objects::nonNull).count();
        assertThat(succeeded).isEqualTo(5);
        assertThat(rejected.get()).isEqualTo(5);
        assertThat(balanceOf(spender)).isEqualByComparingTo("0.00");
        assertThat(balanceOf(shop)).isEqualByComparingTo("50000.00");
    }

    private AppUser newUserWithWallet(String prefix) {
        AppUser user = new AppUser();
        user.setFullName("Concurrency User");
        user.setEmail(prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@smartpay.dev");
        user.setPasswordHash("not-used-in-this-test");
        user = users.save(user);
        financeService.createDefaultWallet(user);
        return user;
    }

    private long accountIdOf(AppUser user) {
        return accounts.findByUserOrderById(user).get(0).getId();
    }

    private BigDecimal balanceOf(AppUser user) {
        return accounts.findByUserOrderById(user).get(0).getBalance();
    }

    private List<Map<String, Object>> runInParallel(int threads, Callable<Map<String, Object>> task)
            throws Exception {
        return runInParallel(threads, java.util.Collections.nCopies(threads, task));
    }

    private List<Map<String, Object>> runInParallel(int threads, List<Callable<Map<String, Object>>> tasks)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGun = new CountDownLatch(1);
        try {
            List<Future<Map<String, Object>>> futures = tasks.stream()
                    .map(task -> pool.submit(() -> {
                        startGun.await();
                        return task.call();
                    }))
                    .toList();
            startGun.countDown();
            List<Map<String, Object>> results = new java.util.ArrayList<>();
            for (Future<Map<String, Object>> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
