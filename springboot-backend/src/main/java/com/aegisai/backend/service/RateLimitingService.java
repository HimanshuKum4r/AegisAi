package com.aegisai.backend.service;

import com.aegisai.backend.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

/**
 * Redis-based sliding window rate limiter using atomic Lua scripts.
 *
 * The Lua script performs INCR + EXPIRE atomically, preventing the race condition
 * where a key can live forever without a TTL.
 *
 * When Redis is unavailable, fails CLOSED — rejects the request to prevent abuse.
 *
 * Hierarchy:
 *   1. API Key rate limit (if applicable)
 *   2. User rate limit
 *   3. Tenant rate limit (global cap)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RateLimitingService {

    private static final String RATE_KEY_PREFIX = "aegis:ratelimit:";

    /**
     * Atomic Lua script: INCR + conditional EXPIRE.
     * Returns the current count after increment.
     * If the key is new (count == 1), sets the TTL.
     */
    private static final String LUA_INCREMENT_EXPIRE = """
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local windowSeconds = tonumber(ARGV[2])
            local current = redis.call('INCR', key)
            if current == 1 then
                redis.call('EXPIRE', key, windowSeconds)
            end
            return current
            """;

    private static final String LUA_CHECK_AND_INCREMENT = """
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local windowSeconds = tonumber(ARGV[2])
            local current = redis.call('GET', key)
            if current and tonumber(current) >= limit then
                return -1
            end
            local newCount = redis.call('INCR', key)
            if newCount == 1 then
                redis.call('EXPIRE', key, windowSeconds)
            end
            return newCount
            """;

    @Value("${aegis.rate-limiting.default-rpm:60}")
    private int defaultRpm;

    @Value("${aegis.rate-limiting.tenant-rph:1000}")
    private int defaultTenantRph;

    private final RedisTemplate<String, String> redisTemplate;
    private final DefaultRedisScript<Long> incrementExpireScript;
    private final DefaultRedisScript<Long> checkAndIncrementScript;

    /**
     * Checks and increments the rate limit counter for a user.
     * @throws RateLimitExceededException if limit exceeded
     */
    public void checkUserLimit(UUID userId, int limitRpm) {
        int effective = limitRpm > 0 ? limitRpm : defaultRpm;
        String key = RATE_KEY_PREFIX + "user:" + userId;
        enforceLimit(key, effective, Duration.ofMinutes(1), "User rate limit exceeded");
    }

    /**
     * Checks and increments the tenant-level hourly limit.
     * @throws RateLimitExceededException if limit exceeded
     */
    public void checkTenantLimit(UUID tenantId) {
        String key = RATE_KEY_PREFIX + "tenant:" + tenantId;
        enforceLimit(key, defaultTenantRph, Duration.ofHours(1), "Tenant rate limit exceeded");
    }

    /**
     * Checks rate limit for an API key.
     */
    public void checkApiKeyLimit(UUID apiKeyId, int limitRpm) {
        int effective = limitRpm > 0 ? limitRpm : defaultRpm;
        String key = RATE_KEY_PREFIX + "apikey:" + apiKeyId;
        enforceLimit(key, effective, Duration.ofMinutes(1), "API key rate limit exceeded");
    }

    private void enforceLimit(String key, int limit, Duration windowDuration, String errorMessage) {
        try {
            Long result = redisTemplate.execute(checkAndIncrementScript,
                    Collections.singletonList(key),
                    String.valueOf(limit),
                    String.valueOf(windowDuration.getSeconds()));

            if (result == null) {
                log.error("Rate limiter Lua script returned null — failing CLOSED for key={}", key);
                throw new RateLimitExceededException(windowDuration.getSeconds());
            }

            if (result == -1L) {
                Long ttl = redisTemplate.getExpire(key, java.util.concurrent.TimeUnit.SECONDS);
                long retryAfter = ttl != null && ttl > 0 ? ttl : windowDuration.getSeconds();
                log.warn("Rate limit exceeded for key={}, limit={}", key, limit);
                throw new RateLimitExceededException(retryAfter);
            }
        } catch (RateLimitExceededException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Rate limiter Redis error — failing CLOSED for key={}: {}", key, ex.getMessage());
            throw new RateLimitExceededException(windowDuration.getSeconds());
        }
    }

    public long getCurrentCount(String entityType, UUID entityId) {
        String key = RATE_KEY_PREFIX + entityType + ":" + entityId;
        String val = redisTemplate.opsForValue().get(key);
        return val != null ? Long.parseLong(val) : 0;
    }
}
