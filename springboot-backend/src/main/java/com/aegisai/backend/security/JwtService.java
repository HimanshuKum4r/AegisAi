package com.aegisai.backend.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Service
@Slf4j
public class JwtService {

    public static final String TOKEN_TYPE_ACCESS = "ACCESS";

    @Value("${aegis.security.jwt.secret}")
    private String jwtSecret;

    @Value("${aegis.security.jwt.access-token-expiry-ms}")
    private long accessTokenExpiryMs;

    /**
     * Fail fast at startup if the signing secret is missing or too short.
     * A poor secret silently produces forgeable tokens; refuse to boot instead.
     */
    @PostConstruct
    void validateSigningKey() {
        if (jwtSecret == null || jwtSecret.trim().isEmpty()) {
            throw new IllegalStateException("aegis.security.jwt.secret is not configured");
        }
        if (jwtSecret.trim().length() < 32) {
            throw new IllegalStateException(
                    "aegis.security.jwt.secret must be at least 32 characters (got " + jwtSecret.trim().length() + ")");
        }
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.trim().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(UUID userId, String email, UUID tenantId, Set<String> permissions) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(email.toLowerCase())
                .claim("userId", userId.toString())
                .claim("tenantId", tenantId.toString())
                .claim("permissions", permissions)
                .claim("type", TOKEN_TYPE_ACCESS)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessTokenExpiryMs))
                .signWith(getSigningKey())
                .compact();
    }

    public boolean isTokenValid(String token) {
        try {
            getClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    public boolean isTokenExpired(String token) {
        try {
            return getExpiration(token).before(new Date());
        } catch (ExpiredJwtException e) {
            // Expired tokens cannot be parsed into Claims — expiry is exactly the failure.
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return true;
        }
    }

    public String extractEmail(String token) {
        return getClaim(token, Claims::getSubject);
    }

    public UUID extractUserId(String token) {
        String id = getClaim(token, claims -> claims.get("userId", String.class));
        return UUID.fromString(id);
    }

    public UUID extractTenantId(String token) {
        String id = getClaim(token, claims -> claims.get("tenantId", String.class));
        return UUID.fromString(id);
    }

    public String extractTokenType(String token) {
        return getClaim(token, claims -> claims.get("type", String.class));
    }

    public String extractTokenId(String token) {
        return getClaim(token, Claims::getId);
    }

    @SuppressWarnings("unchecked")
    public List<String> extractPermissions(String token) {
        return getClaim(token, claims -> claims.get("permissions", List.class));
    }

    public Date getExpiration(String token) {
        return getClaim(token, Claims::getExpiration);
    }

    public long getExpirationMillis(String token) {
        return getExpiration(token).getTime();
    }

    private <T> T getClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = getClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}