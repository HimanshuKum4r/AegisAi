package com.aegisai.backend.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Tracks failed login attempts per email address in Redis.
 * After exceeding the threshold, the user account is locked.
 * The counter automatically expires after the lockout duration.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BruteForceProtectionService {

    private static final String ATTEMPT_KEY_PREFIX = "aegis:brute:attempts:";
    private static final String LOCK_KEY_PREFIX = "aegis:brute:lock:";

    @Value("${aegis.security.brute-force.max-attempts}")
    private int maxAttempts;

    @Value("${aegis.security.brute-force.lockout-duration-minutes}")
    private int lockoutDurationMinutes;

    private final RedisTemplate<String, String> redisTemplate;

    public void recordFailedAttempt(String email) {
        String attemptsKey = ATTEMPT_KEY_PREFIX + email.toLowerCase();
        String lockKey = LOCK_KEY_PREFIX + email.toLowerCase();

        Long attempts = redisTemplate.opsForValue().increment(attemptsKey);
        redisTemplate.expire(attemptsKey, Duration.ofMinutes(lockoutDurationMinutes));

        if (attempts != null && attempts >= maxAttempts) {
            redisTemplate.opsForValue().set(lockKey, "locked", Duration.ofMinutes(lockoutDurationMinutes));
            log.warn("Account locked due to brute force: {}", email);
        }
    }

    public void clearFailedAttempts(String email) {
        redisTemplate.delete(ATTEMPT_KEY_PREFIX + email.toLowerCase());
        redisTemplate.delete(LOCK_KEY_PREFIX + email.toLowerCase());
    }

    public boolean isBlocked(String email) {
        String lockKey = LOCK_KEY_PREFIX + email.toLowerCase();
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(lockKey));
        } catch (Exception e) {
            log.error("Redis unavailable for brute force check — failing CLOSED: {}", e.getMessage());
            return true;
        }
    }

    public int getFailedAttempts(String email) {
        String attemptsKey = ATTEMPT_KEY_PREFIX + email.toLowerCase();
        String count = redisTemplate.opsForValue().get(attemptsKey);
        return count != null ? Integer.parseInt(count) : 0;
    }

    public long getRemainingLockoutSeconds(String email) {
        String lockKey = LOCK_KEY_PREFIX + email.toLowerCase();
        Long ttl = redisTemplate.getExpire(lockKey, java.util.concurrent.TimeUnit.SECONDS);
        return ttl != null && ttl > 0 ? ttl : 0;
    }
}
