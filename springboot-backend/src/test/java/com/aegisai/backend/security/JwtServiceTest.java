package com.aegisai.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32chars!!";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(jwtService, "accessTokenExpiryMs", 900_000L);
        jwtService.validateSigningKey();
    }

    @Test
    void generateAccessToken_embedsLowercaseSubjectUserTenantJtiAndAccessType() {
        String token = jwtService.generateAccessToken(
                USER_ID, "Test.User@Example.com", TENANT_ID, Set.of("GATEWAY_ACCESS"));

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractEmail(token)).isEqualTo("test.user@example.com");
        assertThat(jwtService.extractUserId(token)).isEqualTo(USER_ID);
        assertThat(jwtService.extractTenantId(token)).isEqualTo(TENANT_ID);
        assertThat(jwtService.extractTokenId(token)).isNotBlank();
        assertThat(jwtService.extractTokenType(token)).isEqualTo(JwtService.TOKEN_TYPE_ACCESS);
        assertThat(jwtService.extractPermissions(token)).contains("GATEWAY_ACCESS");
        assertThat(jwtService.getExpiration(token)).isAfter(new Date());
    }

    @Test
    void isTokenValid_rejectsTamperedToken() {
        String token = jwtService.generateAccessToken(USER_ID, "a@b.com", TENANT_ID, Set.of());
        int mid = token.length() / 2;
        String tampered = token.substring(0, mid) + "X" + token.substring(mid + 1);

        assertThat(jwtService.isTokenValid(tampered)).isFalse();
    }

    @Test
    void isTokenExpired_detectsExpiredToken() {
        ReflectionTestUtils.setField(jwtService, "accessTokenExpiryMs", -1000L);
        String token = jwtService.generateAccessToken(USER_ID, "a@b.com", TENANT_ID, Set.of());

        assertThat(jwtService.isTokenExpired(token)).isTrue();
    }

    @Test
    void validateSigningKey_rejectsMissingSecret() {
        JwtService svc = new JwtService();
        ReflectionTestUtils.setField(svc, "jwtSecret", null);

        assertThatThrownBy(svc::validateSigningKey)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    void validateSigningKey_rejectsShortSecret() {
        JwtService svc = new JwtService();
        ReflectionTestUtils.setField(svc, "jwtSecret", "too-short");

        assertThatThrownBy(svc::validateSigningKey)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32");
    }
}