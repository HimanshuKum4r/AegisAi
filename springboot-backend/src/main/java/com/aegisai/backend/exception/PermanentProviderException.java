package com.aegisai.backend.exception;

/**
 * Indicates a permanent provider error that should NOT be retried.
 * Examples: 400 bad request, 401 unauthorized, 403 forbidden, invalid model, policy blocked.
 */
public class PermanentProviderException extends LlmProviderException {
    private final int httpStatus;

    public PermanentProviderException(String provider, String message, int httpStatus, Throwable cause) {
        super(provider, message, cause);
        this.httpStatus = httpStatus;
    }

    public PermanentProviderException(String provider, String message, int httpStatus) {
        super(provider, message);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
