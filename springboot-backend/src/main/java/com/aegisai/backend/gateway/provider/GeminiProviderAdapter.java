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
 * Google Gemini provider adapter using WebClient.
 * Supports gemini-1.5-pro, gemini-1.5-flash, gemini-2.0-flash, etc.
 */
@Component
@Slf4j
public class GeminiProviderAdapter implements LlmProviderAdapter {

    private static final String PROVIDER_NAME = "gemini";

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ProviderErrorHandler errorHandler;
    private final PricingService pricingService;

    @Value("${aegis.providers.gemini.api-key}")
    private String apiKey;

    @Value("${aegis.providers.gemini.timeout-seconds:60}")
    private int timeoutSeconds;

    public GeminiProviderAdapter(
            @Value("${aegis.providers.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            ObjectMapper objectMapper,
            ProviderErrorHandler errorHandler,
            PricingService pricingService) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl.endsWith("/") ? baseUrl : baseUrl + "/")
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
        return PROVIDER_NAME.equalsIgnoreCase(providerName) || "google".equalsIgnoreCase(providerName);
    }

    @Override
    public GatewayResponse complete(GatewayRequest request) {
        long startTime = System.currentTimeMillis();
        String model = request.getModel();

        try {
            ObjectNode body = buildRequestBody(request);

            JsonNode response = webClient.post()
                    .uri("models/{model}:generateContent?key={key}", model, apiKey)
                    .bodyValue(body.toString())
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();

            if (response == null) {
                throw new LlmProviderException(PROVIDER_NAME, "Empty response from Gemini API");
            }

            return parseResponse(response, model, System.currentTimeMillis() - startTime);

        } catch (LlmProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            throw errorHandler.classify(PROVIDER_NAME, ex);
        }
    }

    @Override
    public Flux<String> stream(GatewayRequest request) {
        String model = request.getModel();
        ObjectNode body = buildRequestBody(request);

        return webClient.post()
                .uri("models/{model}:streamGenerateContent?alt=sse&key={key}", model, apiKey)
                .bodyValue(body.toString())
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .filter(line -> line.startsWith("data: "))
                .map(line -> {
                    try {
                        String json = line.substring(6);
                        JsonNode chunk = objectMapper.readTree(json);
                        return chunk.at("/candidates/0/content/parts/0/text").asText("");
                    } catch (Exception e) {
                        return "";
                    }
                })
                .filter(text -> !text.isEmpty())
                .onErrorMap(WebClientResponseException.class,
                        ex -> new LlmProviderException(PROVIDER_NAME, "Streaming error: " + ex.getMessage(), ex));
    }

    private ObjectNode buildRequestBody(GatewayRequest request) {
        ObjectNode body = objectMapper.createObjectNode();

        // Build contents array from messages
        ArrayNode contents = body.putArray("contents");

        if (request.getMessages() != null && !request.getMessages().isEmpty()) {
            for (GatewayRequest.Message msg : request.getMessages()) {
                ObjectNode content = contents.addObject();
                // Gemini uses "user" and "model" roles
                content.put("role", "assistant".equals(msg.getRole()) ? "model" : "user");
                ArrayNode parts = content.putArray("parts");
                parts.addObject().put("text", msg.getContent());
            }
        } else {
            // Single message
            String prompt = request.getSystemPrompt() != null
                    ? request.getSystemPrompt() + "\n\n" + request.getUserMessage()
                    : request.getUserMessage();
            ObjectNode content = contents.addObject();
            content.put("role", "user");
            content.putArray("parts").addObject().put("text", prompt);
        }

        // Generation config
        ObjectNode genConfig = body.putObject("generationConfig");
        if (request.getTemperature() != null) {
            genConfig.put("temperature", request.getTemperature());
        }
        if (request.getMaxTokens() != null) {
            genConfig.put("maxOutputTokens", request.getMaxTokens());
        }

        return body;
    }

    private GatewayResponse parseResponse(JsonNode response, String model, long latencyMs) {
        String content = response.at("/candidates/0/content/parts/0/text").asText("");
        String finishReason = response.at("/candidates/0/finishReason").asText("");
        int promptTokens = response.at("/usageMetadata/promptTokenCount").asInt(0);
        int completionTokens = response.at("/usageMetadata/candidatesTokenCount").asInt(0);
        int totalTokens = response.at("/usageMetadata/totalTokenCount").asInt(0);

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
}
