package com.aegisai.backend.gateway;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.exception.PermanentProviderException;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.gateway.provider.LlmProviderAdapter;
import com.aegisai.backend.gateway.provider.ProviderErrorHandler;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class LlmRouter {

    private static final int MAX_RETRIES = 3;

    private final List<LlmProviderAdapter> adapters;
    private final ProviderErrorHandler errorHandler;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    @Value("${aegis.gateway.default-provider:openai}")
    private String defaultProvider;

    @Value("${aegis.gateway.fallback-enabled:true}")
    private boolean fallbackEnabled;

    public LlmRouter(
            List<LlmProviderAdapter> adapters,
            ProviderErrorHandler errorHandler,
            CircuitBreakerRegistry circuitBreakerRegistry) {
        this.adapters = adapters;
        this.errorHandler = errorHandler;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        log.info("LlmRouter initialized with {} provider adapters: {}",
                adapters.size(),
                adapters.stream().map(LlmProviderAdapter::getProviderName).toList());
    }

    public GatewayResponse route(GatewayRequest request) {
        String providerName = request.getProvider() != null ? request.getProvider() : defaultProvider;
        LlmProviderAdapter adapter = findAdapter(providerName);
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(providerName);

        if (circuitBreaker.getState() == CircuitBreaker.State.OPEN) {
            log.warn("Circuit breaker for [{}] is OPEN, attempting fallback", providerName);
            return handleFallback(providerName, request,
                    new LlmProviderException(providerName, "Circuit breaker is OPEN"));
        }

        LlmProviderException lastException = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                GatewayResponse response = adapter.complete(request);
                circuitBreaker.onSuccess(0, TimeUnit.MILLISECONDS);
                return response;
            } catch (Exception ex) {
                lastException = toLlmProviderException(providerName, ex);
                log.warn("Provider [{}] attempt {}/{} failed: {}",
                        providerName, attempt, MAX_RETRIES, lastException.getMessage());

                if (lastException instanceof PermanentProviderException) {
                    circuitBreaker.onError(0, TimeUnit.MILLISECONDS, lastException);
                    throw lastException;
                }

                if (attempt < MAX_RETRIES) {
                    try {
                        Thread.sleep(100L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        circuitBreaker.onError(0, TimeUnit.MILLISECONDS, lastException);
        return handleFallback(providerName, request, lastException);
    }

    public Flux<String> routeStream(GatewayRequest request) {
        String providerName = request.getProvider() != null ? request.getProvider() : defaultProvider;
        LlmProviderAdapter adapter = findAdapter(providerName);
        return adapter.stream(request)
                .onErrorMap(Exception.class, ex -> {
                    if (ex instanceof LlmProviderException) return ex;
                    return errorHandler.classify(providerName, ex);
                });
    }

    private GatewayResponse handleFallback(String failedProvider, GatewayRequest request, LlmProviderException ex) {
        if (fallbackEnabled && !defaultProvider.equalsIgnoreCase(failedProvider)) {
            log.warn("Provider {} failed, attempting fallback to {}: {}",
                    failedProvider, defaultProvider, ex.getMessage());
            LlmProviderAdapter fallback = findAdapter(defaultProvider);
            GatewayRequest fallbackRequest = GatewayRequest.builder()
                    .tenantId(request.getTenantId())
                    .userId(request.getUserId())
                    .departmentId(request.getDepartmentId())
                    .apiKeyId(request.getApiKeyId())
                    .correlationId(request.getCorrelationId())
                    .provider(defaultProvider)
                    .model(getDefaultModel(defaultProvider))
                    .systemPrompt(request.getSystemPrompt())
                    .userMessage(request.getUserMessage())
                    .messages(request.getMessages())
                    .temperature(request.getTemperature())
                    .maxTokens(request.getMaxTokens())
                    .stream(request.isStream())
                    .build();

            try {
                return fallback.complete(fallbackRequest);
            } catch (Exception fallbackEx) {
                throw errorHandler.classify(defaultProvider, fallbackEx);
            }
        }
        throw ex;
    }

    private LlmProviderException toLlmProviderException(String provider, Throwable t) {
        if (t instanceof LlmProviderException lpe) {
            return lpe;
        }
        if (t.getCause() instanceof LlmProviderException lpe) {
            return lpe;
        }
        if (t instanceof Exception ex) {
            return errorHandler.classify(provider, ex);
        }
        return new LlmProviderException(provider, t.getMessage(), t);
    }

    private LlmProviderAdapter findAdapter(String providerName) {
        return adapters.stream()
                .filter(a -> a.supports(providerName))
                .findFirst()
                .orElseThrow(() -> new LlmProviderException(providerName,
                        "No provider adapter found for: " + providerName + ". Available: " +
                        adapters.stream().map(LlmProviderAdapter::getProviderName).toList()));
    }

    private String getDefaultModel(String provider) {
        return switch (provider.toLowerCase()) {
            case "openai" -> "gpt-4o-mini";
            case "gemini", "google" -> "gemini-1.5-flash";
            case "anthropic", "claude" -> "claude-3-haiku-20240307";
            case "ollama" -> "llama3";
            default -> "gpt-4o-mini";
        };
    }
}
