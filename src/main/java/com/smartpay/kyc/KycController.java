package com.smartpay.kyc;

import com.smartpay.auth.AppUser;
import com.smartpay.common.ApiException;
import com.smartpay.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/kyc")public class KycController {
    private final KycRepository kycRepository;

    public KycController(KycRepository kycRepository) {
        this.kycRepository = kycRepository;
    }

    @GetMapping
    public Map<String, Object> get(@CurrentUser AppUser user) {
        return view(profile(user));
    }

    @PostMapping("/submit")
    public Map<String, Object> submit(@CurrentUser AppUser user, @RequestBody Map<String, String> request) {
        KycProfile profile = profile(user);
        profile.setPan(request.getOrDefault("pan", ""));
        profile.setPhone(request.getOrDefault("phone", ""));
        profile.setOtp("123456");
        profile.setStatus("OTP_SENT");
        return view(kycRepository.save(profile));
    }

    @PostMapping("/verify-otp")
    public Map<String, Object> verify(@CurrentUser AppUser user, @RequestBody Map<String, String> request) {
        KycProfile profile = profile(user);
        if (!"OTP_SENT".equals(profile.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Submit your KYC details first to receive an OTP");
        }
        if (profile.getOtp() == null || !profile.getOtp().equals(request.get("otp"))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid OTP. Demo OTP is 123456");
        }
        profile.setStatus("VERIFIED");
        profile.setOtp("");
        return view(kycRepository.save(profile));
    }

    private KycProfile profile(AppUser user) {
        return kycRepository.findByUser(user).orElseGet(() -> {
            KycProfile profile = new KycProfile();
            profile.setUser(user);
            return kycRepository.save(profile);
        });
    }

    private Map<String, Object> view(KycProfile profile) {
        return Map.of(
                "id", profile.getId(),
                "status", profile.getStatus(),
                "pan", mask(profile.getPan()),
                "phone", mask(profile.getPhone()),
                "updatedAt", profile.getUpdatedAt().toString(),
                "demoOtp", "OTP_SENT".equals(profile.getStatus()) ? "123456" : ""
        );
    }

    private String mask(String value) {
        if (value == null || value.length() < 4) {
            return "";
        }
        return "****" + value.substring(value.length() - 4);
    }
}
