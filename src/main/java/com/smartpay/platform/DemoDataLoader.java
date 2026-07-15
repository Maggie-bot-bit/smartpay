package com.smartpay.platform;

import com.smartpay.auth.AppUser;
import com.smartpay.auth.AppUserRepository;
import com.smartpay.finance.FinanceService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DemoDataLoader implements CommandLineRunner {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final FinanceService financeService;

    public DemoDataLoader(AppUserRepository users, PasswordEncoder passwordEncoder, FinanceService financeService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.financeService = financeService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        createUser("Demo User", "demo@smartpay.dev", "password", "USER");
        createUser("Risk Receiver", "risk@smartpay.dev", "password", "USER");
        createUser("Admin User", "admin@smartpay.dev", "password", "ADMIN");
    }

    private void createUser(String fullName, String email, String password, String role) {
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        AppUser user = new AppUser();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        users.save(user);
        financeService.createDefaultWallet(user);
    }
}
