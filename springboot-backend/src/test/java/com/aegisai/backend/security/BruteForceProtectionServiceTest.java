package com.aegisai.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BruteForceProtectionServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private BruteForceProtectionService service;

    @BeforeEach
    void setUp() {
        service = new BruteForceProtectionService(redisTemplate);
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "lockoutDurationMinutes", 15);
    }

    @Test
    void recordFailedAttempt_normalizesEmailAndLocksAtThreshold() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment("aegis:brute:attempts:u@x.com")).thenReturn(5L);

        service.recordFailedAttempt("U@X.com");

        verify(valueOps).set(eq("aegis:brute:lock:u@x.com"), eq("locked"), any(Duration.class));
    }

    @Test
    void recordFailedAttempt_belowThresholdDoesNotLock() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment("aegis:brute:attempts:u@x.com")).thenReturn(4L);

        service.recordFailedAttempt("u@x.com");

        verify(valueOps, never()).set(eq("aegis:brute:lock:u@x.com"), eq("locked"), any(Duration.class));
    }

    @Test
    void isBlocked_trueWhenLockKeyExists() {
        when(redisTemplate.hasKey("aegis:brute:lock:u@x.com")).thenReturn(true);

        assertThat(service.isBlocked("u@x.com")).isTrue();
    }

    @Test
    void isBlocked_failsClosedWhenRedisUnavailable() {
        when(redisTemplate.hasKey(anyString())).thenThrow(new RuntimeException("redis down"));

        assertThat(service.isBlocked("u@x.com")).isTrue();
    }

    @Test
    void clearFailedAttempts_deletesBothKeys() {
        service.clearFailedAttempts("u@x.com");

        verify(redisTemplate).delete("aegis:brute:attempts:u@x.com");
        verify(redisTemplate).delete("aegis:brute:lock:u@x.com");
    }
}