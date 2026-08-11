package com.aegisai.backend.gateway.provider;

import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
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
 * Ollama local provider adapter — connects to a self-hosted Ollama instance.
 * Compatible with any model served by Ollama (llama3, mistral, phi, etc.)
 * No cost tracking since it's local inference.
 */
@Component
@Slf4j
public class OllamaProviderAdapter implements LlmProviderAdapter {

    private static final String PROVIDER_NAME = "ollama";

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ProviderErrorHandler errorHandler;

    @Value("${aegis.providers.ollama.timeout-seconds:120}")
    private int timeoutSeconds;

    public OllamaProviderAdapter(
            @Value("${aegis.providers.ollama.base-url:http://localhost:11434}") String baseUrl,
            ObjectMapper objectMapper,
            ProviderErrorHandler errorHandler) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.objectMapper = objectMapper;
        this.errorHandler = errorHandler;
    }

    @Override
    public String getProviderName() { return PROVIDER_NAME; }

    @Override
    public boolean supports(String providerName) {
        return PROVIDER_NAME.equalsIgnoreCase(providerName);
    }

    @Override
    public GatewayResponse complete(GatewayRequest request) {
        long startTime = System.currentTimeMillis();

        try {
            ObjectNode body = buildChatRequestBody(request, false);

            JsonNode response = webClient.post()
                    .uri("/api/chat")
                    .bodyValue(body.toString())
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();

            if (response == null) {
                throw new LlmProviderException(PROVIDER_NAME, "Empty response from Ollama");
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
        ObjectNode body = buildChatRequestBody(request, true);

        return webClient.post()
                .uri("/api/chat")
                .bodyValue(body.toString())
                .retrieve()
                .bodyToFlux(String.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .map(line -> {
                    try {
                        JsonNode chunk = objectMapper.readTree(line);
                        if (!chunk.at("/done").asBoolean(false)) {
                            return chunk.at("/message/content").asText("");
                        }
                        return "";
                    } catch (Exception e) {
                        return "";
                    }
                })
                .filter(text -> !text.isEmpty())
                .onErrorMap(ex -> new LlmProviderException(PROVIDER_NAME, "Streaming error: " + ex.getMessage(), ex));
    }

    private ObjectNode buildChatRequestBody(GatewayRequest request, boolean stream) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", request.getModel());
        body.put("stream", stream);

        ArrayNode messages = body.putArray("messages");

        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            messages.addObject().put("role", "system").put("content", request.getSystemPrompt());
        }

        if (request.getMessages() != null && !request.getMessages().isEmpty()) {
            for (GatewayRequest.Message msg : request.getMessages()) {
                messages.addObject().put("role", msg.getRole()).put("content", msg.getContent());
            }
        } else if (request.getUserMessage() != null) {
            messages.addObject().put("role", "user").put("content", request.getUserMessage());
        }

        ObjectNode options = body.putObject("options");
        if (request.getTemperature() != null) {
            options.put("temperature", request.getTemperature());
        }
        if (request.getMaxTokens() != null) {
            options.put("num_predict", request.getMaxTokens());
        }

        return body;
    }

    private GatewayResponse parseResponse(JsonNode response, String model, long latencyMs) {
        String content = response.at("/message/content").asText("");
        String doneReason = response.at("/done_reason").asText("");
        int promptEvalCount = response.at("/prompt_eval_count").asInt(0);
        int evalCount = response.at("/eval_count").asInt(0);

        return GatewayResponse.builder()
                .responseText(content)
                .model(model)
                .provider(PROVIDER_NAME)
                .finishReason(doneReason)
                .promptTokens(promptEvalCount)
                .completionTokens(evalCount)
                .totalTokens(promptEvalCount + evalCount)
                .costUsd(BigDecimal.ZERO) // Local inference — no cost
                .latencyMs(latencyMs)
                .issuesTriggered(new ArrayList<>())
                .build();
    }
}
