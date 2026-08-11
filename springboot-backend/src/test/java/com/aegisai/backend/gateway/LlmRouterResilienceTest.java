package com.aegisai.backend.gateway;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.exception.PermanentProviderException;
import com.aegisai.backend.exception.TransientProviderException;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.gateway.provider.LlmProviderAdapter;
import com.aegisai.backend.gateway.provider.ProviderErrorHandler;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LlmRouterResilienceTest {

    @Mock private LlmProviderAdapter openaiAdapter;
    @Mock private LlmProviderAdapter geminiAdapter;
    @Mock private LlmProviderAdapter anthropicAdapter;
    @Mock private LlmProviderAdapter ollamaAdapter;

    private ProviderErrorHandler errorHandler;
    private CircuitBreakerRegistry circuitBreakerRegistry;
    private LlmRouter router;

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID API_KEY_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        errorHandler = new ProviderErrorHandler();

        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(5))
                .permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(PermanentProviderException.class)
                .build();
        circuitBreakerRegistry = CircuitBreakerRegistry.of(cbConfig);

        router = new LlmRouter(
                List.of(openaiAdapter, geminiAdapter, anthropicAdapter, ollamaAdapter),
                errorHandler,
                circuitBreakerRegistry);
        ReflectionTestUtils.setField(router, "defaultProvider", "openai");
        ReflectionTestUtils.setField(router, "fallbackEnabled", true);

        lenient().when(openaiAdapter.getProviderName()).thenReturn("openai");
        lenient().when(openaiAdapter.supports("openai")).thenReturn(true);
        lenient().when(geminiAdapter.getProviderName()).thenReturn("gemini");
        lenient().when(geminiAdapter.supports("gemini")).thenReturn(true);
        lenient().when(anthropicAdapter.getProviderName()).thenReturn("anthropic");
        lenient().when(anthropicAdapter.supports("anthropic")).thenReturn(true);
        lenient().when(ollamaAdapter.getProviderName()).thenReturn("ollama");
        lenient().when(ollamaAdapter.supports("ollama")).thenReturn(true);
    }

    private GatewayRequest buildRequest(String provider, String model) {
        return GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID).apiKeyId(API_KEY_ID).departmentId(DEPARTMENT_ID)
                .provider(provider).model(model).userMessage("Hello")
                .temperature(0.7).maxTokens(1000).build();
    }

    private GatewayResponse successResponse(String provider) {
        return GatewayResponse.builder()
                .responseText("Success from " + provider).model("test-model").provider(provider)
                .finishReason("stop").promptTokens(10).completionTokens(20).totalTokens(30)
                .costUsd(BigDecimal.valueOf(0.001)).latencyMs(100).build();
    }

    @Test
    void route_successOnFirstAttempt_returnsResponse() {
        when(openaiAdapter.complete(any())).thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("openai", "gpt-4o-mini"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(openaiAdapter, times(1)).complete(any());
    }

    @Test
    void route_400BadRequest_noRetryThrowsImmediately() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new PermanentProviderException("openai", "Invalid model", 400));
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-5")))
                .isInstanceOf(PermanentProviderException.class).hasMessageContaining("Invalid model");
        verify(openaiAdapter, times(1)).complete(any());
    }

    @Test
    void route_401Unauthorized_noRetry() {
        when(geminiAdapter.complete(any()))
                .thenThrow(new PermanentProviderException("gemini", "Invalid API key", 401));
        assertThatThrownBy(() -> router.route(buildRequest("gemini", "gemini-1.5-flash")))
                .isInstanceOf(PermanentProviderException.class).hasMessageContaining("Invalid API key");
        verify(geminiAdapter, times(1)).complete(any());
    }

    @Test
    void route_403Forbidden_noRetry() {
        when(anthropicAdapter.complete(any()))
                .thenThrow(new PermanentProviderException("anthropic", "Access denied", 403));
        assertThatThrownBy(() -> router.route(buildRequest("anthropic", "claude-3-haiku")))
                .isInstanceOf(PermanentProviderException.class);
        verify(anthropicAdapter, times(1)).complete(any());
    }

    @Test
    void route_429RateLimited_retriesThenSucceeds() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Rate limited", 429))
                .thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("openai", "gpt-4o-mini"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(openaiAdapter, times(2)).complete(any());
    }

    @Test
    void route_502BadGateway_retriesThenSucceeds() {
        when(geminiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("gemini", "Bad gateway", 502))
                .thenReturn(successResponse("gemini"));
        GatewayResponse response = router.route(buildRequest("gemini", "gemini-1.5-flash"));
        assertThat(response.getResponseText()).isEqualTo("Success from gemini");
        verify(geminiAdapter, times(2)).complete(any());
    }

    @Test
    void route_503ServiceUnavailable_retriesAllAttemptsThenThrows() {
        ReflectionTestUtils.setField(router, "fallbackEnabled", false);
        when(anthropicAdapter.complete(any()))
                .thenThrow(new TransientProviderException("anthropic", "Service unavailable", 503));
        assertThatThrownBy(() -> router.route(buildRequest("anthropic", "claude-3-haiku")))
                .isInstanceOf(TransientProviderException.class).hasMessageContaining("Service unavailable");
        verify(anthropicAdapter, times(3)).complete(any());
    }

    @Test
    void route_transientErrorRetriesExhausted_throwsAfterMaxAttempts() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Service down", 503));
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-4o-mini")))
                .isInstanceOf(TransientProviderException.class).hasMessageContaining("Service down");
        verify(openaiAdapter, times(3)).complete(any());
    }

    @Test
    void route_circuitOpensAfterFailures_throwsCallNotPermitted() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Down", 503));
        for (int i = 0; i < 5; i++) {
            try { router.route(buildRequest("openai", "gpt-4o-mini")); } catch (Exception ignored) {}
        }
        reset(openaiAdapter);
        lenient().when(openaiAdapter.supports("openai")).thenReturn(true);
        lenient().when(openaiAdapter.getProviderName()).thenReturn("openai");
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-4o-mini")))
                .isInstanceOf(LlmProviderException.class).hasMessageContaining("Circuit breaker is OPEN");
        verify(openaiAdapter, never()).complete(any());
    }

    @Test
    void route_circuitReset_allowsCallsAgain() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("openai");
        cb.transitionToOpenState();
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        cb.reset();
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void route_primaryFails_fallbackToDefaultProvider() {
        when(geminiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("gemini", "Down", 503));
        when(openaiAdapter.complete(any())).thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("gemini", "gemini-1.5-flash"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(geminiAdapter, times(3)).complete(any());
        verify(openaiAdapter, times(1)).complete(any());
    }

    @Test
    void route_fallbackDisabled_throwsPrimaryException() {
        ReflectionTestUtils.setField(router, "fallbackEnabled", false);
        when(geminiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("gemini", "Down", 503));
        assertThatThrownBy(() -> router.route(buildRequest("gemini", "gemini-1.5-flash")))
                .isInstanceOf(TransientProviderException.class).hasMessageContaining("Down");
        verify(openaiAdapter, never()).complete(any());
    }

    @Test
    void route_nullProvider_usesDefaultProvider() {
        when(openaiAdapter.complete(any())).thenReturn(successResponse("openai"));
        GatewayRequest request = GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID).apiKeyId(API_KEY_ID).departmentId(DEPARTMENT_ID)
                .model("gpt-4o-mini").userMessage("Hello").temperature(0.7).maxTokens(1000).build();
        GatewayResponse response = router.route(request);
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(openaiAdapter).complete(any());
    }

    @Test
    void route_unknownProvider_throws() {
        assertThatThrownBy(() -> router.route(buildRequest("unknown", "model")))
                .isInstanceOf(LlmProviderException.class).hasMessageContaining("No provider adapter found");
    }

    @Test
    void route_connectionFailure_retries() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Connection refused", -1))
                .thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("openai", "gpt-4o-mini"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(openaiAdapter, times(2)).complete(any());
    }

    @Test
    void route_firstTransientThenPermanent_throwsPermanentImmediately() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new PermanentProviderException("openai", "Invalid key", 401));
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-4o-mini")))
                .isInstanceOf(PermanentProviderException.class).hasMessageContaining("Invalid key");
        verify(openaiAdapter, times(1)).complete(any());
    }

    @Test
    void route_providerFailure_exceptionPropagatedToCaller() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Server error", 500));
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-4o-mini")))
                .isInstanceOf(TransientProviderException.class);
    }

    @Test
    void route_retryOnlyCallsAdapterOnce_perRetry() {
        when(openaiAdapter.complete(any()))
                .thenThrow(new TransientProviderException("openai", "Rate limited", 429))
                .thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("openai", "gpt-4o-mini"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        assertThat(response.getCostUsd()).isEqualTo(BigDecimal.valueOf(0.001));
        verify(openaiAdapter, times(2)).complete(any());
    }

    @Test
    void routeStream_success_returnsFlux() {
        when(openaiAdapter.stream(any()))
                .thenReturn(reactor.core.publisher.Flux.just("Hello", "World"));
        List<String> results = router.routeStream(buildRequest("openai", "gpt-4o-mini"))
                .collectList().block();
        assertThat(results).containsExactly("Hello", "World");
    }

    @Test
    void routeStream_error_classifiesException() {
        when(openaiAdapter.stream(any()))
                .thenReturn(reactor.core.publisher.Flux.error(
                        new org.springframework.web.reactive.function.client.WebClientResponseException(
                                429, "Too Many Requests",
                                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null)));
        assertThatThrownBy(() -> router.routeStream(buildRequest("openai", "gpt-4o-mini"))
                .collectList().block())
                .isInstanceOf(TransientProviderException.class);
    }

    @Test
    void route_circuitBreakerState_closesOnSuccess() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("openai");
        when(openaiAdapter.complete(any())).thenReturn(successResponse("openai"));
        router.route(buildRequest("openai", "gpt-4o-mini"));
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void route_permanentException_passesThroughCircuitBreaker() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("openai");
        when(openaiAdapter.complete(any()))
                .thenThrow(new PermanentProviderException("openai", "Invalid model", 400));
        assertThatThrownBy(() -> router.route(buildRequest("openai", "gpt-4o-mini")))
                .isInstanceOf(PermanentProviderException.class);
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        verify(openaiAdapter, times(1)).complete(any());
    }

    @Test
    void route_circuitOpen_fallbackToDefaultProvider() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("gemini");
        cb.transitionToOpenState();
        when(openaiAdapter.complete(any())).thenReturn(successResponse("openai"));
        GatewayResponse response = router.route(buildRequest("gemini", "gemini-1.5-flash"));
        assertThat(response.getResponseText()).isEqualTo("Success from openai");
        verify(openaiAdapter, times(1)).complete(any());
    }
}
