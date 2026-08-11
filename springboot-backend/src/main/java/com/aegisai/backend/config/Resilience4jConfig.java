package com.aegisai.backend.config;

import io.github.resilience4j.common.circuitbreaker.configuration.CircuitBreakerConfigCustomizer;
import io.github.resilience4j.common.retry.configuration.RetryConfigCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Programmatic Resilience4j configuration for per-provider circuit breakers and retries.
 * Config values mirror application.yml but are applied programmatically for clarity.
 */
@Configuration
public class Resilience4jConfig {

    /**
     * CircuitBreaker customizer for OpenAI provider.
     */
    @Bean
    public CircuitBreakerConfigCustomizer openaiCircuitBreakerCustomizer() {
        return CircuitBreakerConfigCustomizer.of("openai",
                builder -> builder
                        .slidingWindowSize(10)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(30))
                        .permittedNumberOfCallsInHalfOpenState(3)
                        .ignoreExceptions(com.aegisai.backend.exception.PermanentProviderException.class)
        );
    }

    /**
     * CircuitBreaker customizer for Gemini provider.
     */
    @Bean
    public CircuitBreakerConfigCustomizer geminiCircuitBreakerCustomizer() {
        return CircuitBreakerConfigCustomizer.of("gemini",
                builder -> builder
                        .slidingWindowSize(10)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(30))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .ignoreExceptions(com.aegisai.backend.exception.PermanentProviderException.class)
        );
    }

    /**
     * CircuitBreaker customizer for Anthropic provider.
     */
    @Bean
    public CircuitBreakerConfigCustomizer anthropicCircuitBreakerCustomizer() {
        return CircuitBreakerConfigCustomizer.of("anthropic",
                builder -> builder
                        .slidingWindowSize(10)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(30))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .ignoreExceptions(com.aegisai.backend.exception.PermanentProviderException.class)
        );
    }

    /**
     * CircuitBreaker for Ollama — more lenient since it's local.
     */
    @Bean
    public CircuitBreakerConfigCustomizer ollamaCircuitBreakerCustomizer() {
        return CircuitBreakerConfigCustomizer.of("ollama",
                builder -> builder
                        .slidingWindowSize(5)
                        .failureRateThreshold(70)
                        .waitDurationInOpenState(Duration.ofSeconds(15))
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .ignoreExceptions(com.aegisai.backend.exception.PermanentProviderException.class)
        );
    }

    /**
     * Retry customizer for OpenAI — transient-only retries.
     */
    @Bean
    public RetryConfigCustomizer openaiRetryCustomizer() {
        return RetryConfigCustomizer.of("openai",
                builder -> builder
                        .maxAttempts(3)
                        .waitDuration(Duration.ofSeconds(1))
                        .retryExceptions(
                                com.aegisai.backend.exception.TransientProviderException.class
                        )
                        .ignoreExceptions(
                                com.aegisai.backend.exception.PermanentProviderException.class
                        )
        );
    }

    /**
     * Retry customizer for Gemini.
     */
    @Bean
    public RetryConfigCustomizer geminiRetryCustomizer() {
        return RetryConfigCustomizer.of("gemini",
                builder -> builder
                        .maxAttempts(3)
                        .waitDuration(Duration.ofSeconds(1))
                        .retryExceptions(
                                com.aegisai.backend.exception.TransientProviderException.class
                        )
                        .ignoreExceptions(
                                com.aegisai.backend.exception.PermanentProviderException.class
                        )
        );
    }

    /**
     * Retry customizer for Anthropic.
     */
    @Bean
    public RetryConfigCustomizer anthropicRetryCustomizer() {
        return RetryConfigCustomizer.of("anthropic",
                builder -> builder
                        .maxAttempts(3)
                        .waitDuration(Duration.ofSeconds(1))
                        .retryExceptions(
                                com.aegisai.backend.exception.TransientProviderException.class
                        )
                        .ignoreExceptions(
                                com.aegisai.backend.exception.PermanentProviderException.class
                        )
        );
    }

    /**
     * Retry customizer for Ollama.
     */
    @Bean
    public RetryConfigCustomizer ollamaRetryCustomizer() {
        return RetryConfigCustomizer.of("ollama",
                builder -> builder
                        .maxAttempts(2)
                        .waitDuration(Duration.ofMillis(500))
                        .retryExceptions(
                                com.aegisai.backend.exception.TransientProviderException.class
                        )
                        .ignoreExceptions(
                                com.aegisai.backend.exception.PermanentProviderException.class
                        )
        );
    }
}
