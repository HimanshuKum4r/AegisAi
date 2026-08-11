package com.aegisai.backend.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Date;

/**
 * Manages a Redis-backed blacklist of revoked access tokens.
 * When a user logs out or a token is explicitly revoked, the JTI
 * (or full token) is stored in Redis with a TTL matching the token's
 * remaining lifetime. Any authenticated request with a blacklisted
 * token will be rejected by the JwtAuthFilter.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TokenBlacklistService {

    private static final String BLACKLIST_KEY_PREFIX = "aegis:blacklist:token:";

    private final RedisTemplate<String, String> redisTemplate;
    private final JwtService jwtService;

    /**
     * Adds an access token to the blacklist.
     * TTL is set to the remaining lifetime of the token.
     */
    public void blacklist(String token) {
        try {
            Date expiration = jwtService.getExpiration(token);
            long remainingMs = expiration.getTime() - System.currentTimeMillis();

            if (remainingMs > 0) {
                String key = BLACKLIST_KEY_PREFIX + token;
                redisTemplate.opsForValue().set(key, "revoked", Duration.ofMillis(remainingMs));
                log.debug("Token blacklisted, expires in {}ms", remainingMs);
            }
        } catch (Exception e) {
            log.warn("Failed to blacklist token: {}", e.getMessage());
        }
    }

    /**
     * Checks if a token has been blacklisted.
     * When Redis is unavailable, fails CLOSED — rejects the token
     * to prevent a compromised/revoked token from being accepted.
     */
    public boolean isBlacklisted(String token) {
        String key = BLACKLIST_KEY_PREFIX + token;
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            log.error("Redis unavailable for token blacklist check — failing CLOSED: {}", e.getMessage());
            return true;
        }
    }
}
