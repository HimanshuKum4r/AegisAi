package com.aegisai.backend.exception;

/**
 * Indicates a transient provider error that is safe to retry.
 * Examples: 429 rate limit, 502/503/504 server errors, connection timeouts.
 */
public class TransientProviderException extends LlmProviderException {
    private final int httpStatus;

    public TransientProviderException(String provider, String message, int httpStatus, Throwable cause) {
        super(provider, message, cause);
        this.httpStatus = httpStatus;
    }

    public TransientProviderException(String provider, String message, int httpStatus) {
        super(provider, message);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
