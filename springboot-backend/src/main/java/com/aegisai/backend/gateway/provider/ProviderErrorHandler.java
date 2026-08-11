package com.aegisai.backend.gateway.provider;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.exception.TransientProviderException;
import com.aegisai.backend.exception.PermanentProviderException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Set;

/**
 * Classifies provider errors as transient (retryable) or permanent (non-retryable).
 * Transient: 429, 502, 503, 504, connection failures, timeouts.
 * Permanent: 400, 401, 403, invalid model, policy block, budget block.
 */
@Component
@Slf4j
public class ProviderErrorHandler {

    private static final Set<Integer> TRANSIENT_STATUS_CODES = Set.of(
            HttpStatus.TOO_MANY_REQUESTS.value(),
            HttpStatus.BAD_GATEWAY.value(),
            HttpStatus.SERVICE_UNAVAILABLE.value(),
            HttpStatus.GATEWAY_TIMEOUT.value()
    );

    private static final Set<Integer> PERMANENT_STATUS_CODES = Set.of(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.UNAUTHORIZED.value(),
            HttpStatus.FORBIDDEN.value(),
            HttpStatus.NOT_FOUND.value()
    );

    /**
     * Takes a raw exception from a provider adapter and wraps it in the correct
     * subtype so Resilience4j retry can decide whether to retry.
     */
    public LlmProviderException classify(String provider, Exception ex) {
        // WebClient HTTP response errors
        if (ex instanceof WebClientResponseException wcre) {
            int status = wcre.getStatusCode().value();
            String message = extractMessage(wcre.getResponseBodyAsString());

            if (status == 429) {
                log.warn("Provider [{}] rate limited (429): {}", provider, message);
                return new TransientProviderException(provider,
                        "Rate limited: " + message, 429, wcre);
            }
            if (TRANSIENT_STATUS_CODES.contains(status)) {
                log.warn("Provider [{}] transient error ({}): {}", provider, status, message);
                return new TransientProviderException(provider,
                        "Server error " + status + ": " + message, status, wcre);
            }
            if (PERMANENT_STATUS_CODES.contains(status)) {
                log.error("Provider [{}] permanent error ({}): {}", provider, status, message);
                return new PermanentProviderException(provider,
                        "Client error " + status + ": " + message, status, wcre);
            }
            // Other status codes — treat as permanent to be safe
            log.error("Provider [{}] unexpected error ({}): {}", provider, status, message);
            return new PermanentProviderException(provider,
                    "API error " + status + ": " + message, status, wcre);
        }

        // Network-level failures — transient
        if (ex instanceof ConnectException || ex.getCause() instanceof ConnectException) {
            log.warn("Provider [{}] connection failed: {}", provider, ex.getMessage());
            return new TransientProviderException(provider,
                    "Connection failed: " + ex.getMessage(), -1, ex);
        }
        if (ex instanceof SocketTimeoutException || ex.getCause() instanceof SocketTimeoutException) {
            log.warn("Provider [{}] socket timeout: {}", provider, ex.getMessage());
            return new TransientProviderException(provider,
                    "Socket timeout: " + ex.getMessage(), -1, ex);
        }

        // TimeoutException from WebClient .timeout() — transient
        if (ex.getMessage() != null &&
                (ex.getMessage().contains("Timeout") || ex.getMessage().toLowerCase().contains("timed out"))) {
            log.warn("Provider [{}] request timed out: {}", provider, ex.getMessage());
            return new TransientProviderException(provider,
                    "Request timed out: " + ex.getMessage(), -1, ex);
        }

        // Already classified
        if (ex instanceof LlmProviderException lpe) {
            return lpe;
        }

        // Everything else — treat as permanent
        log.error("Provider [{}] unknown error: {}", provider, ex.getMessage());
        return new PermanentProviderException(provider,
                "Unknown error: " + ex.getMessage(), -1, ex);
    }

    /**
     * Checks if an exception is transient (safe to retry).
     */
    public boolean isTransient(LlmProviderException ex) {
        return ex instanceof TransientProviderException;
    }

    private String extractMessage(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "No details";
        }
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            com.fasterxml.jackson.databind.JsonNode node = mapper.readTree(responseBody);
            String msg = node.at("/error/message").asText(null);
            if (msg != null) return msg;
            msg = node.at("/error").asText(null);
            if (msg != null) return msg;
        } catch (Exception ignored) {}
        // Truncate long bodies
        return responseBody.length() > 200 ? responseBody.substring(0, 200) + "..." : responseBody;
    }
}
