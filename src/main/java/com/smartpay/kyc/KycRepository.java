package com.smartpay.kyc;

import com.smartpay.auth.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KycRepository extends JpaRepository<KycProfile, Long> {
    Optional<KycProfile> findByUser(AppUser user);
}
