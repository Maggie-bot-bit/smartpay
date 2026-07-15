package com.smartpay.payment;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    List<Transfer> findBySenderOrRecipientOrderByCreatedAtDesc(AppUser sender, AppUser recipient);

    List<Transfer> findByStatusOrderByCreatedAtAsc(String status);

    long countByStatus(String status);
}
