package com.aegisai.backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_GATEWAY)
public class LlmProviderException extends RuntimeException {
    private final String provider;

    public LlmProviderException(String provider, String message) {
        super(String.format("[%s] %s", provider, message));
        this.provider = provider;
    }

    public LlmProviderException(String provider, String message, Throwable cause) {
        super(String.format("[%s] %s", provider, message), cause);
        this.provider = provider;
    }

    public String getProvider() {
        return provider;
    }
}
