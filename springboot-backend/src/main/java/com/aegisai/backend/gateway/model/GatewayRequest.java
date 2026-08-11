package com.aegisai.backend.gateway.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
public class GatewayRequest {
    private UUID tenantId;
    private UUID userId;
    private UUID departmentId;
    private UUID apiKeyId;
    private String correlationId;

    private String provider;
    private String model;

    private String systemPrompt;
    private String userMessage;
    private List<Message> messages;

    private Double temperature;
    private Integer maxTokens;
    private boolean stream;

    private Map<String, Object> providerParameters;

    @Data
    @Builder
    public static class Message {
        private String role; // "system", "user", "assistant"
        private String content;
    }
}
