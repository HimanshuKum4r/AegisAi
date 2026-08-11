package com.aegisai.backend.service;

import com.aegisai.backend.exception.RateLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitingServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private DefaultRedisScript<Long> incrementExpireScript;

    @Mock
    private DefaultRedisScript<Long> checkAndIncrementScript;

    @Mock
    private ValueOperations<String, String> valueOps;

    private RateLimitingService rateLimitingService;

    @BeforeEach
    void setUp() {
        rateLimitingService = new RateLimitingService(redisTemplate, incrementExpireScript, checkAndIncrementScript);
        ReflectionTestUtils.setField(rateLimitingService, "defaultRpm", 60);
        ReflectionTestUtils.setField(rateLimitingService, "defaultTenantRph", 1000);
    }

    // ===== Test 1: Request within rate limit =====
    @Test
    void checkUserLimit_withinLimit_doesNotThrow() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(1L);

        UUID userId = UUID.randomUUID();
        rateLimitingService.checkUserLimit(userId, 10);

        verify(redisTemplate).execute(eq(checkAndIncrementScript), anyList(), eq("10"), eq("60"));
    }

    @Test
    void checkTenantLimit_withinLimit_doesNotThrow() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(1L);

        UUID tenantId = UUID.randomUUID();
        rateLimitingService.checkTenantLimit(tenantId);

        verify(redisTemplate).execute(eq(checkAndIncrementScript), anyList(), eq("1000"), eq("3600"));
    }

    // ===== Test 2: Request exceeding rate limit =====
    @Test
    void checkUserLimit_exceedsLimit_throwsRateLimitException() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(-1L);
        when(redisTemplate.getExpire(anyString(), eq(java.util.concurrent.TimeUnit.SECONDS)))
                .thenReturn(45L);

        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() -> rateLimitingService.checkUserLimit(userId, 10))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("45");
    }

    @Test
    void checkApiKeyLimit_exceedsLimit_throwsRateLimitException() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(-1L);
        when(redisTemplate.getExpire(anyString(), eq(java.util.concurrent.TimeUnit.SECONDS)))
                .thenReturn(30L);

        UUID apiKeyId = UUID.randomUUID();
        assertThatThrownBy(() -> rateLimitingService.checkApiKeyLimit(apiKeyId, 5))
                .isInstanceOf(RateLimitExceededException.class);
    }

    // ===== Test 3: Lua script returns null (Redis failure) =====
    @Test
    void checkUserLimit_luaScriptReturnsNull_failsClosed() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(null);

        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() -> rateLimitingService.checkUserLimit(userId, 10))
                .isInstanceOf(RateLimitExceededException.class);
    }

    // ===== Test 4: Redis unavailable (connection error) =====
    @Test
    void checkUserLimit_redisConnectionError_failsClosed() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenThrow(new RuntimeException("Redis connection refused"));

        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() -> rateLimitingService.checkUserLimit(userId, 10))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void checkTenantLimit_redisConnectionError_failsClosed() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenThrow(new RuntimeException("Connection timed out"));

        UUID tenantId = UUID.randomUUID();
        assertThatThrownBy(() -> rateLimitingService.checkTenantLimit(tenantId))
                .isInstanceOf(RateLimitExceededException.class);
    }

    // ===== Test 5: Default RPM used when limitRpm is 0 =====
    @Test
    void checkUserLimit_zeroLimit_usesDefaultRpm() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(1L);

        UUID userId = UUID.randomUUID();
        rateLimitingService.checkUserLimit(userId, 0);

        verify(redisTemplate).execute(eq(checkAndIncrementScript), anyList(), eq("60"), eq("60"));
    }

    // ===== Test 6: getCurrentCount =====
    @Test
    void getCurrentCount_returnsZero_whenKeyMissing() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenReturn(null);

        UUID userId = UUID.randomUUID();
        long count = rateLimitingService.getCurrentCount("user", userId);
        assertThat(count).isEqualTo(0);
    }

    @Test
    void getCurrentCount_returnsValue_whenKeyExists() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenReturn("42");

        UUID userId = UUID.randomUUID();
        long count = rateLimitingService.getCurrentCount("user", userId);
        assertThat(count).isEqualTo(42);
    }

    // ===== Test 7: Rate limit retry-after is from TTL =====
    @Test
    void checkUserLimit_retryAfterFromTtl() {
        when(redisTemplate.execute(eq(checkAndIncrementScript), anyList(), anyString(), anyString()))
                .thenReturn(-1L);
        when(redisTemplate.getExpire(anyString(), eq(java.util.concurrent.TimeUnit.SECONDS)))
                .thenReturn(55L);

        UUID userId = UUID.randomUUID();
        RateLimitExceededException ex = catchThrowableOfType(
                () -> rateLimitingService.checkUserLimit(userId, 10),
                RateLimitExceededException.class);

        assertThat(ex.getRetryAfterSeconds()).isEqualTo(55);
    }
}
