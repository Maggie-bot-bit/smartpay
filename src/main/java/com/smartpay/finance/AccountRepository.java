package com.smartpay.finance;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findByUserOrderById(AppUser user);

    /**
     * ID-only projection so callers can pick an account to lock without pulling a
     * (potentially soon-stale) entity into the persistence context first.
     */
    @Query("select a.id from Account a where a.user = :user and a.status = 'ACTIVE' order by a.id")
    List<Long> findActiveAccountIdsByUser(@Param("user") AppUser user);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findWithLockById(@Param("id") Long id);
}
