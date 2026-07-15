package com.smartpay.finance;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface TransactionRepository extends JpaRepository<TransactionRecord, Long> {
    List<TransactionRecord> findTop20ByUserOrderByCreatedAtDesc(AppUser user);

    List<TransactionRecord> findByUserAndCreatedAtAfter(AppUser user, Instant since);

    long countByUser(AppUser user);

    @Query("select t.category, sum(t.amount) from TransactionRecord t where t.user = :user and t.type = 'DEBIT' group by t.category")
    List<Object[]> expenseByCategory(AppUser user);
}
