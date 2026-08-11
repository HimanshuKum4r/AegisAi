package com.aegisai.backend.gateway.provider;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.service.PricingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;

/**
 * Anthropic Claude provider adapter using WebClient.
 * Supports claude-3-5-sonnet, claude-3-opus, claude-3-haiku, etc.
 */
@Component
@Slf4j
public class AnthropicProviderAdapter implements LlmProviderAdapter {

    private static final String PROVIDER_NAME = "anthropic";

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ProviderErrorHandler errorHandler;
    private final PricingService pricingService;

    @Value("${aegis.providers.anthropic.api-key}")
    private String apiKey;

    @Value("${aegis.providers.anthropic.api-version:2023-06-01}")
    private String apiVersion;

    @Value("${aegis.providers.anthropic.timeout-seconds:60}")
    private int timeoutSeconds;

    public AnthropicProviderAdapter(
            @Value("${aegis.providers.anthropic.base-url:https://api.anthropic.com/v1}") String baseUrl,
            ObjectMapper objectMapper,
            ProviderErrorHandler errorHandler,
            PricingService pricingService) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.objectMapper = objectMapper;
        this.errorHandler = errorHandler;
        this.pricingService = pricingService;
    }

    @Override
    public String getProviderName() { return PROVIDER_NAME; }

    @Override
    public boolean supports(String providerName) {
        return PROVIDER_NAME.equalsIgnoreCase(providerName) || "claude".equalsIgnoreCase(providerName);
    }

    @Override
    public GatewayResponse complete(GatewayRequest request) {
        long startTime = System.currentTimeMillis();

        try {
            ObjectNode body = buildRequestBody(request, false);

            JsonNode response = webClient.post()
                    .uri("/messages")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", apiVersion)
                    .bodyValue(body.toString())
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();

            if (response == null) {
                throw new LlmProviderException(PROVIDER_NAME, "Empty response from Anthropic API");
            }

            return parseResponse(response, request.getModel(), System.currentTimeMillis() - startTime);

        } catch (LlmProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            throw errorHandler.classify(PROVIDER_NAME, ex);
        }
    }

    @Override
    public Flux<String> stream(GatewayRequest request) {
        ObjectNode body = buildRequestBody(request, true);

        return webClient.post()
                .uri("/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", apiVersion)
                .bodyValue(body.toString())
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .filter(line -> line.startsWith("data: "))
                .map(line -> {
                    try {
                        String json = line.substring(6);
                        JsonNode chunk = objectMapper.readTree(json);
                        if ("content_block_delta".equals(chunk.at("/type").asText())) {
                            return chunk.at("/delta/text").asText("");
                        }
                        return "";
                    } catch (Exception e) {
                        return "";
                    }
                })
                .filter(text -> !text.isEmpty())
                .onErrorMap(WebClientResponseException.class,
                        ex -> new LlmProviderException(PROVIDER_NAME, "Streaming error: " + ex.getMessage(), ex));
    }

    private ObjectNode buildRequestBody(GatewayRequest request, boolean stream) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", request.getModel());
        body.put("stream", stream);

        if (request.getMaxTokens() != null) {
            body.put("max_tokens", request.getMaxTokens());
        } else {
            body.put("max_tokens", 4096); // Required field in Anthropic API
        }
        if (request.getTemperature() != null) {
            body.put("temperature", request.getTemperature());
        }

        // System prompt is a top-level field in Anthropic API
        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            body.put("system", request.getSystemPrompt());
        }

        ArrayNode messages = body.putArray("messages");
        if (request.getMessages() != null && !request.getMessages().isEmpty()) {
            for (GatewayRequest.Message msg : request.getMessages()) {
                // Anthropic only supports user/assistant roles
                if ("user".equals(msg.getRole()) || "assistant".equals(msg.getRole())) {
                    ObjectNode msgNode = messages.addObject();
                    msgNode.put("role", msg.getRole());
                    msgNode.put("content", msg.getContent());
                }
            }
        } else if (request.getUserMessage() != null) {
            ObjectNode msgNode = messages.addObject();
            msgNode.put("role", "user");
            msgNode.put("content", request.getUserMessage());
        }

        return body;
    }

    private GatewayResponse parseResponse(JsonNode response, String model, long latencyMs) {
        String content = response.at("/content/0/text").asText("");
        String stopReason = response.at("/stop_reason").asText("");
        int inputTokens = response.at("/usage/input_tokens").asInt(0);
        int outputTokens = response.at("/usage/output_tokens").asInt(0);

        BigDecimal cost = pricingService.calculateCost(PROVIDER_NAME, model, inputTokens, outputTokens);

        return GatewayResponse.builder()
                .responseText(content)
                .model(model)
                .provider(PROVIDER_NAME)
                .finishReason(stopReason)
                .promptTokens(inputTokens)
                .completionTokens(outputTokens)
                .totalTokens(inputTokens + outputTokens)
                .costUsd(cost)
                .latencyMs(latencyMs)
                .issuesTriggered(new ArrayList<>())
                .build();
    }
}
