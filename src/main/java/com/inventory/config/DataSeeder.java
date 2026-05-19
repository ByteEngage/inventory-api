package com.inventory.config;

import com.inventory.model.*;
import com.inventory.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements CommandLineRunner {

    private final ProductRepository  productRepository;
    private final SaleRepository     saleRepository;
    private final UserRepository     userRepository;
    private final ApplicationContext ctx;

    /** Fetched at runtime — avoids any Spring circular-bean-creation edge cases */
    private PasswordEncoder encoder() {
        return ctx.getBean(PasswordEncoder.class);
    }

    @Override
    public void run(String... args) {
        seedUsers();
        if (productRepository.count() == 0) {

        }
        log.info("✅ Startup complete — Swagger: http://localhost:8080/swagger-ui");
    }

    // ── Users ──────────────────────────────────────────────────────────────────
    private void seedUsers() {
        createIfAbsent("admin",     "admin@inventory.com",
            "Admin@123",     roles("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_USER"));
        createIfAbsent("manager",   "manager@inventory.com",
            "Manager@123",   roles("ROLE_MANAGER", "ROLE_USER"));
        createIfAbsent("warehouse", "warehouse@inventory.com",
            "Warehouse@123", roles("ROLE_WAREHOUSE", "ROLE_USER"));
    }

    private void createIfAbsent(String username, String email,
                                 String rawPassword, Set<String> roles) {
        if (userRepository.existsByUsername(username)) return;
        userRepository.save(User.builder()
            .username(username)
            .email(email)
            .password(encoder().encode(rawPassword))
            .roles(roles)
            .enabled(true)
            .build());
        log.info("👤 Created user: {} / {}", username, rawPassword);
    }

    /** Returns a mutable HashSet — required by Hibernate @ElementCollection */
    private Set<String> roles(String... r) {
        return new HashSet<>(Arrays.asList(r));
    }

}
