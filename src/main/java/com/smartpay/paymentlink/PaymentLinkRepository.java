package com.smartpay.paymentlink;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentLinkRepository extends JpaRepository<PaymentLink, Long> {
    Optional<PaymentLink> findByCode(String code);

    boolean existsByCode(String code);

    List<PaymentLink> findByOwnerOrderByCreatedAtDesc(AppUser owner);
}
