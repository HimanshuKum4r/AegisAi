package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.auth.AuthResponse;
import com.aegisai.backend.api.dto.auth.LoginRequest;
import com.aegisai.backend.api.dto.auth.RefreshTokenRequest;
import com.aegisai.backend.api.dto.auth.RegisterRequest;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Role;
import com.aegisai.backend.domain.entity.Tenant;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.repository.RoleRepository;
import com.aegisai.backend.repository.TenantRepository;
import com.aegisai.backend.repository.UserRepository;
import com.aegisai.backend.security.BruteForceProtectionService;
import com.aegisai.backend.security.JwtService;
import com.aegisai.backend.security.RefreshTokenService;
import com.aegisai.backend.security.TokenBlacklistService;
import com.aegisai.backend.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Tenant registration and user login endpoints")
@Slf4j
public class AuthController {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuditService auditService;
    private final AuthenticationManager authenticationManager;
    private final BruteForceProtectionService bruteForceProtectionService;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @PostMapping("/register")
    @Operation(summary = "Register a new tenant organization and its admin account")
    @Transactional
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest req,
            HttpServletRequest request) {

        String normalizedEmail = req.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("User with this corporate email address already exists", "EMAIL_EXISTS"));
        }

        // 1. Create Tenant
        String generatedSlug = req.getOrganizationName().toLowerCase().replaceAll("[^a-z0-9]+", "-");

        Tenant tenant = Tenant.builder()
                .name(req.getOrganizationName())
                .domain(req.getDomain())
                .slug(generatedSlug)
                .isActive(true)
                .build();
        Tenant savedTenant = tenantRepository.save(tenant);

        // 2. Fetch TENANT_ADMIN role
        Role adminRole = roleRepository.findByName("TENANT_ADMIN")
                .orElseThrow(() -> new IllegalStateException("TENANT_ADMIN role not found in system initialization"));

        // 3. Create User
        User user = User.builder()
                .tenant(savedTenant)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .firstName(req.getFirstName())
                .lastName(req.getLastName())
                .isActive(true)
                .isEmailVerified(true) // auto-verify for dev testing
                .roles(Set.of(adminRole))
                .build();
        User savedUser = userRepository.save(user);

        // 4. Generate Tokens
        Set<String> permissions = adminRole.getPermissions().stream()
                .map(p -> p.getName())
                .collect(Collectors.toSet());

        String accessToken = jwtService.generateAccessToken(savedUser.getId(), normalizedEmail, savedTenant.getId(), permissions);
        String ipAddress = request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");
        String refreshToken = refreshTokenService.createRefreshToken(savedUser, userAgent, ipAddress);

        auditService.log(savedTenant.getId(), savedUser.getId(), AuditEventType.USER_CREATED,
                "User", savedUser.getId().toString(), "Register organization admin",
                "New tenant registered: " + savedTenant.getName(), ipAddress, userAgent, null, Map.of(), true, null);

        AuthResponse authResponse = buildAuthResponse(savedUser, savedTenant, Set.of(adminRole.getName()), permissions, accessToken, refreshToken);

        return ResponseEntity.status(201).body(ApiResponse.success("Registration successful", authResponse));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user credentials and issue tokens")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest req,
            HttpServletRequest request) {

        String normalizedEmail = req.getEmail().trim().toLowerCase();
        String ipAddress = request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");

        // Brute-force / lockout gate before attempting credential verification.
        if (bruteForceProtectionService.isBlocked(normalizedEmail)) {
            auditService.log(null, null, AuditEventType.LOGIN_FAILED, "User", null,
                    "Login blocked (locked)", "Too many failed attempts for: " + normalizedEmail,
                    ipAddress, userAgent, null, Map.of(), false, "ACCOUNT_LOCKED");
            throw new LockedException("Account locked");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, req.getPassword()));
        } catch (BadCredentialsException e) {
            bruteForceProtectionService.recordFailedAttempt(normalizedEmail);
            userRepository.findByEmail(normalizedEmail).ifPresent(u -> {
                userRepository.incrementFailedLoginCount(normalizedEmail);
                auditService.log(u.getTenant().getId(), u.getId(), AuditEventType.LOGIN_FAILED,
                        "User", u.getId().toString(), "User login failed",
                        "Invalid credentials for: " + normalizedEmail, ipAddress, userAgent,
                        null, Map.of(), false, "INVALID_CREDENTIALS");
            });
            throw e;
        } catch (AuthenticationException e) {
            throw e;
        }

        User user = (User) authentication.getPrincipal();
        Tenant tenant = user.getTenant();

        // Success — clear throttling state and record successful login.
        bruteForceProtectionService.clearFailedAttempts(normalizedEmail);
        userRepository.resetFailedLoginCount(user.getId());
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        Set<String> permissions = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(p -> p.getName())
                .collect(Collectors.toSet());

        String accessToken = jwtService.generateAccessToken(user.getId(), normalizedEmail, tenant.getId(), permissions);
        String refreshToken = refreshTokenService.createRefreshToken(user, userAgent, ipAddress);

        auditService.log(tenant.getId(), user.getId(), AuditEventType.LOGIN,
                "User", user.getId().toString(), "User login success",
                "User logged in from " + ipAddress, ipAddress, userAgent, null, Map.of(), true, null);

        AuthResponse authResponse = buildAuthResponse(user, tenant, roles, permissions, accessToken, refreshToken);

        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue new access token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest req,
            HttpServletRequest request) {

        String ipAddress = request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");

        // Atomically validate + rotate. Detects reuse which revokes all sessions.
        RefreshTokenService.RotationResult result = refreshTokenService.rotateRefreshToken(
                req.getRefreshToken(), userAgent, ipAddress);
        User user = result.user();

        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        Set<String> permissions = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(p -> p.getName())
                .collect(Collectors.toSet());

        String newAccessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getTenant().getId(), permissions);

        auditService.log(user.getTenant().getId(), user.getId(), AuditEventType.TOKEN_REFRESHED,
                "User", user.getId().toString(), "Refresh token rotated",
                "Access token reissued", ipAddress, userAgent, null, Map.of(), true, null);

        AuthResponse authResponse = buildAuthResponse(user, user.getTenant(), roles, permissions,
                newAccessToken, result.refreshToken());

        return ResponseEntity.ok(ApiResponse.success("Tokens rotated successfully", authResponse));
    }

    @PostMapping("/logout")
    @Operation(summary = "Blacklist token and logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestHeader(value = "X-Refresh-Token", required = false) String refreshToken,
            HttpServletRequest request) {

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            tokenBlacklistService.blacklist(token);
        }

        if (refreshToken != null && !refreshToken.isBlank()) {
            try {
                User user = refreshTokenService.validateRefreshToken(refreshToken);
                refreshTokenService.revokeRefreshToken(refreshToken);
                auditService.log(user.getTenant().getId(), user.getId(), AuditEventType.LOGOUT,
                        "User", user.getId().toString(), "User logout",
                        "User logged out", request.getRemoteAddr(), request.getHeader("User-Agent"),
                        null, Map.of(), true, null);
            } catch (Exception e) {
                log.debug("Refresh token revocation during logout: {}", e.getMessage());
            }
        }

        return ResponseEntity.ok(ApiResponse.success("Logged out successfully", null));
    }

    private AuthResponse buildAuthResponse(User user, Tenant tenant, Set<String> roles,
                                           Set<String> permissions, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .expiresIn(900) // 15 minutes
                .tokenType("Bearer")
                .user(AuthResponse.UserInfo.builder()
                        .id(user.getId())
                        .email(user.getEmail())
                        .firstName(user.getFirstName())
                        .lastName(user.getLastName())
                        .tenantId(tenant.getId())
                        .tenantName(tenant.getName())
                        .roles(roles)
                        .permissions(permissions)
                        .build())
                .build();
    }
}