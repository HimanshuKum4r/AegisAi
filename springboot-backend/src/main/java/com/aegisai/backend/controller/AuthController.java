package com.aegisai.backend.controller;

import com.aegisai.backend.model.*;
import com.aegisai.backend.repository.TenantRepository;
import com.aegisai.backend.repository.UserRepository;
import com.aegisai.backend.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    public static class AuthRequest {
        public String email;
        public String password;
        public UserRole role; // for registering
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody AuthRequest req) {
        if (userRepository.existsByEmail(req.email)) {
            return ResponseEntity.badRequest().body(Map.of("message", "User with this corporate email already exists"));
        }

        // Establish a default workspace tenant for brand new signups
        Tenant tenant = tenantRepository.findById("tenant_acme").orElseGet(() -> {
            Tenant t = Tenant.builder()
                    .id("tenant_acme")
                    .name("Acme Corporate")
                    .domain("acme.com")
                    .createdAt(LocalDateTime.now())
                    .build();
            return tenantRepository.save(t);
        });

        UserRole assignedRole = req.role != null ? req.role : UserRole.ADMIN;

        User user = User.builder()
                .id("u_" + UUID.randomUUID().toString().substring(0, 8))
                .email(req.email)
                .passwordHash(passwordEncoder.encode(req.password))
                .role(assignedRole)
                .tenant(tenant)
                .build();

        userRepository.save(user);

        String token = jwtUtil.generateToken(user.getEmail(), user.getRole().name(), tenant.getId());

        return ResponseEntity.ok(Map.of(
                "accessToken", token,
                "user", Map.of("email", user.getEmail(), "role", user.getRole().name())
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest req) {
        User user = userRepository.findByEmail(req.email)
                .orElseThrow(() -> new RuntimeException("Email address not found"));

        if (!passwordEncoder.matches(req.password, user.getPasswordHash())) {
            return ResponseEntity.status(401).body(Map.of("message", "Incorrect password credentials"));
        }

        String token = jwtUtil.generateToken(user.getEmail(), user.getRole().name(), user.getTenant().getId());

        return ResponseEntity.ok(Map.of(
                "accessToken", token,
                "user", Map.of("email", user.getEmail(), "role", user.getRole().name())
        ));
    }
}
