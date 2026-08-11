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
import java.util.List;

/**
 * Real OpenAI provider adapter using WebClient.
 * Supports gpt-4o, gpt-4-turbo, gpt-3.5-turbo, and any compatible model.
 * Implements both blocking and streaming modes.
 */
@Component
@Slf4j
public class OpenAIProviderAdapter implements LlmProviderAdapter {

    private static final String PROVIDER_NAME = "openai";

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ProviderErrorHandler errorHandler;
    private final PricingService pricingService;

    @Value("${aegis.providers.openai.api-key}")
    private String apiKey;

    @Value("${aegis.providers.openai.timeout-seconds:60}")
    private int timeoutSeconds;

    public OpenAIProviderAdapter(
            @Value("${aegis.providers.openai.base-url:https://api.openai.com/v1}") String baseUrl,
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
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean supports(String providerName) {
        return PROVIDER_NAME.equalsIgnoreCase(providerName);
    }

    @Override
    public GatewayResponse complete(GatewayRequest request) {
        long startTime = System.currentTimeMillis();

        try {
            ObjectNode body = buildRequestBody(request, false);

            JsonNode response = webClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .bodyValue(body.toString())
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();

            if (response == null) {
                throw new LlmProviderException(PROVIDER_NAME, "Empty response from API");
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
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .bodyValue(body.toString())
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .filter(line -> line.startsWith("data: ") && !line.equals("data: [DONE]"))
                .map(line -> {
                    try {
                        String json = line.substring(6); // Remove "data: "
                        JsonNode chunk = objectMapper.readTree(json);
                        JsonNode delta = chunk.at("/choices/0/delta/content");
                        return delta.isMissingNode() ? "" : delta.asText();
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

        if (request.getTemperature() != null) {
            body.put("temperature", request.getTemperature());
        }
        if (request.getMaxTokens() != null) {
            body.put("max_tokens", request.getMaxTokens());
        }

        ArrayNode messages = body.putArray("messages");

        // Add system prompt if present
        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            ObjectNode systemMsg = messages.addObject();
            systemMsg.put("role", "system");
            systemMsg.put("content", request.getSystemPrompt());
        }

        // Add conversation history
        if (request.getMessages() != null && !request.getMessages().isEmpty()) {
            for (GatewayRequest.Message msg : request.getMessages()) {
                ObjectNode msgNode = messages.addObject();
                msgNode.put("role", msg.getRole());
                msgNode.put("content", msg.getContent());
            }
        } else if (request.getUserMessage() != null) {
            // Single-turn: just the user message
            ObjectNode userMsg = messages.addObject();
            userMsg.put("role", "user");
            userMsg.put("content", request.getUserMessage());
        }

        return body;
    }

    private GatewayResponse parseResponse(JsonNode response, String model, long latencyMs) {
        String content = response.at("/choices/0/message/content").asText("");
        String finishReason = response.at("/choices/0/finish_reason").asText("");
        int promptTokens = response.at("/usage/prompt_tokens").asInt(0);
        int completionTokens = response.at("/usage/completion_tokens").asInt(0);
        int totalTokens = response.at("/usage/total_tokens").asInt(0);

        BigDecimal cost = pricingService.calculateCost(PROVIDER_NAME, model, promptTokens, completionTokens);

        return GatewayResponse.builder()
                .responseText(content)
                .model(model)
                .provider(PROVIDER_NAME)
                .finishReason(finishReason)
                .promptTokens(promptTokens)
                .completionTokens(completionTokens)
                .totalTokens(totalTokens)
                .costUsd(cost)
                .latencyMs(latencyMs)
                .issuesTriggered(new ArrayList<>())
                .build();
    }

    private String extractErrorMessage(String responseBody) {
        try {
            JsonNode node = objectMapper.readTree(responseBody);
            return node.at("/error/message").asText(responseBody);
        } catch (Exception e) {
            return responseBody;
        }
    }
}
