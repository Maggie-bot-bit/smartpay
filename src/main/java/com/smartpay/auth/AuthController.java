package com.smartpay.auth;

import com.smartpay.auth.AuthDtos.AuthResponse;
import com.smartpay.auth.AuthDtos.LoginRequest;
import com.smartpay.auth.AuthDtos.RefreshRequest;
import com.smartpay.auth.AuthDtos.RegisterRequest;
import com.smartpay.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    public Map<String, String> logout(@CurrentUser AppUser user) {
        return Map.of("message", "Logged out", "email", user.getEmail());
    }
}
