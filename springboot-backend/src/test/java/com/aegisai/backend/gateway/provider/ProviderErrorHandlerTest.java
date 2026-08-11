package com.aegisai.backend.gateway.provider;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.exception.PermanentProviderException;
import com.aegisai.backend.exception.TransientProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.*;

class ProviderErrorHandlerTest {

    private ProviderErrorHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ProviderErrorHandler();
    }

    // ===== 429 Too Many Requests =====
    @Test
    void classify_429_returnsTransientProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                429, "Too Many Requests",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(result.getProvider()).isEqualTo("openai");
        assertThat(((TransientProviderException) result).getHttpStatus()).isEqualTo(429);
        assertThat(result.getMessage()).containsIgnoringCase("rate limited");
    }

    // ===== 502 Bad Gateway =====
    @Test
    void classify_502_returnsTransientProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                502, "Bad Gateway",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("gemini", ex);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(((TransientProviderException) result).getHttpStatus()).isEqualTo(502);
    }

    // ===== 503 Service Unavailable =====
    @Test
    void classify_503_returnsTransientProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                503, "Service Unavailable",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("anthropic", ex);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(((TransientProviderException) result).getHttpStatus()).isEqualTo(503);
    }

    // ===== 504 Gateway Timeout =====
    @Test
    void classify_504_returnsTransientProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                504, "Gateway Timeout",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(((TransientProviderException) result).getHttpStatus()).isEqualTo(504);
    }

    // ===== 400 Bad Request =====
    @Test
    void classify_400_returnsPermanentProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                400, "Bad Request",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
        assertThat(((PermanentProviderException) result).getHttpStatus()).isEqualTo(400);
    }

    // ===== 401 Unauthorized =====
    @Test
    void classify_401_returnsPermanentProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                401, "Unauthorized",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("gemini", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
        assertThat(((PermanentProviderException) result).getHttpStatus()).isEqualTo(401);
    }

    // ===== 403 Forbidden =====
    @Test
    void classify_403_returnsPermanentProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                403, "Forbidden",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("anthropic", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
        assertThat(((PermanentProviderException) result).getHttpStatus()).isEqualTo(403);
    }

    // ===== 404 Not Found (unknown status — treated as permanent) =====
    @Test
    void classify_404_returnsPermanentProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                404, "Not Found",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
        assertThat(((PermanentProviderException) result).getHttpStatus()).isEqualTo(404);
    }

    // ===== Connection failure =====
    @Test
    void classify_connectException_returnsTransientProviderException() {
        ConnectException connectEx = new ConnectException("Connection refused");

        LlmProviderException result = handler.classify("ollama", connectEx);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(result.getMessage()).containsIgnoringCase("connection failed");
    }

    // ===== Socket timeout =====
    @Test
    void classify_socketTimeout_returnsTransientProviderException() {
        SocketTimeoutException timeoutEx = new SocketTimeoutException("Read timed out");

        LlmProviderException result = handler.classify("openai", timeoutEx);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(result.getMessage()).containsIgnoringCase("timeout");
    }

    // ===== TimeoutException wrapped =====
    @Test
    void classify_timeoutWrapped_returnsTransientProviderException() {
        Exception timeoutEx = new Exception("Request timed out after 60s");

        LlmProviderException result = handler.classify("gemini", timeoutEx);

        assertThat(result).isInstanceOf(TransientProviderException.class);
    }

    // ===== Unknown error (non-HTTP, non-network) — permanent =====
    @Test
    void classify_unknownException_returnsPermanentProviderException() {
        Exception unknownEx = new IllegalArgumentException("Invalid argument");

        LlmProviderException result = handler.classify("openai", unknownEx);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
    }

    // ===== Already classified LlmProviderException — passed through =====
    @Test
    void classify_alreadyClassified_transient_returnsAsIs() {
        TransientProviderException already = new TransientProviderException("openai", "Already transient", 429);

        LlmProviderException result = handler.classify("openai", already);

        assertThat(result).isSameAs(already);
    }

    @Test
    void classify_alreadyClassified_permanent_returnsAsIs() {
        PermanentProviderException already = new PermanentProviderException("openai", "Already permanent", 400);

        LlmProviderException result = handler.classify("openai", already);

        assertThat(result).isSameAs(already);
    }

    // ===== isTransient helper =====
    @Test
    void isTransient_withTransientProviderException_returnsTrue() {
        TransientProviderException ex = new TransientProviderException("openai", "test", 429);
        assertThat(handler.isTransient(ex)).isTrue();
    }

    @Test
    void isTransient_withPermanentProviderException_returnsFalse() {
        PermanentProviderException ex = new PermanentProviderException("openai", "test", 400);
        assertThat(handler.isTransient(ex)).isFalse();
    }

    @Test
    void isTransient_withPlainLlmProviderException_returnsFalse() {
        LlmProviderException ex = new LlmProviderException("openai", "test");
        assertThat(handler.isTransient(ex)).isFalse();
    }

    // ===== Error message extraction from JSON response body =====
    @Test
    void classify_429WithJsonBody_extractsErrorMessage() {
        String body = "{\"error\":{\"message\":\"Rate limit exceeded. Please slow down.\"}}";
        WebClientResponseException ex = new WebClientResponseException(
                429, "Too Many Requests",
                org.springframework.http.HttpHeaders.EMPTY, body.getBytes(), null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(TransientProviderException.class);
        assertThat(result.getMessage()).contains("Rate limit exceeded");
    }

    @Test
    void classify_400WithNestedJsonBody_extractsErrorMessage() {
        String body = "{\"error\":{\"message\":\"Invalid model: gpt-5\"}}";
        WebClientResponseException ex = new WebClientResponseException(
                400, "Bad Request",
                org.springframework.http.HttpHeaders.EMPTY, body.getBytes(), null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
        assertThat(result.getMessage()).contains("Invalid model");
    }

    // ===== 500 Internal Server Error (unknown status — permanent to be safe) =====
    @Test
    void classify_500_returnsPermanentProviderException() {
        WebClientResponseException ex = new WebClientResponseException(
                500, "Internal Server Error",
                org.springframework.http.HttpHeaders.EMPTY, new byte[0], null);

        LlmProviderException result = handler.classify("openai", ex);

        assertThat(result).isInstanceOf(PermanentProviderException.class);
    }
}
