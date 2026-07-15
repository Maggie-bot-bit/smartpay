package com.smartpay.kyc;

import com.smartpay.auth.AppUser;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "kyc_profiles", indexes = {
        @Index(name = "idx_kyc_user", columnList = "user_id", unique = true)
})
public class KycProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    private AppUser user;

    private String pan;
    private String phone;

    @Column(nullable = false)
    private String status = "NOT_STARTED";

    private String otp;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    public void setUser(AppUser user) {
        this.user = user;
    }

    public String getPan() {
        return pan;
    }

    public void setPan(String pan) {
        this.pan = pan;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public String getOtp() {
        return otp;
    }

    public void setOtp(String otp) {
        this.otp = otp;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
