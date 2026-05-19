package com.inventory.controller;

import com.inventory.dto.*;
import com.inventory.model.User;
import com.inventory.repository.UserRepository;
import com.inventory.security.JwtUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.HashSet;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Register, login, JWT token management")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository        userRepository;
    private final PasswordEncoder       passwordEncoder;
    private final JwtUtils              jwtUtils;

    @PostMapping("/register")
    @Operation(summary = "Register a new user")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequest req) {
        if (userRepository.existsByUsername(req.getUsername())) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Username already taken", 400));
        }
        if (userRepository.existsByEmail(req.getEmail())) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Email already registered", 400));
        }

        User user = User.builder()
            .username(req.getUsername())
            .email(req.getEmail())
            .password(passwordEncoder.encode(req.getPassword()))
            // HashSet — mutable, required by Hibernate @ElementCollection
            .roles(new HashSet<>(Arrays.asList("ROLE_USER")))
            .enabled(true)
            .build();

        userRepository.save(user);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created("User registered successfully", null));
    }

    @PostMapping("/login")
    @Operation(summary = "Login and receive a JWT token")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest req) {
        Authentication auth = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(req.getUsername(), req.getPassword())
        );

        UserDetails userDetails = (UserDetails) auth.getPrincipal();
        String      token       = jwtUtils.generateToken(userDetails);
        User        user        = userRepository.findByUsername(req.getUsername()).orElseThrow();

        AuthResponse response = AuthResponse.builder()
            .token(token)
            .type("Bearer")
            .username(user.getUsername())
            .email(user.getEmail())
            .roles(user.getRoles())
            .expiresIn(86400000L)
            .build();

        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }
}
