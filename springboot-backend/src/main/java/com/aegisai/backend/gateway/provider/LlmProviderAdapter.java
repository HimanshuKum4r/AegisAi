package com.aegisai.backend.gateway.provider;

import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import reactor.core.publisher.Flux;

/**
 * Interface that all LLM provider adapters must implement.
 * Each adapter handles the request/response transformation for its specific provider API.
 */
public interface LlmProviderAdapter {

    /**
     * Returns the provider identifier (e.g., "openai", "gemini", "anthropic")
     */
    String getProviderName();

    /**
     * Non-streaming completion: sends prompt and waits for full response.
     */
    GatewayResponse complete(GatewayRequest request);

    /**
     * Streaming completion: returns a Flux of partial response strings.
     * Each emission is a chunk of the response text.
     */
    Flux<String> stream(GatewayRequest request);

    /**
     * Checks if this adapter can handle the given provider name.
     */
    boolean supports(String providerName);
}
