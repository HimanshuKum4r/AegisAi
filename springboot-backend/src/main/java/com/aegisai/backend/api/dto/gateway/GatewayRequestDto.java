package com.aegisai.backend.api.dto.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class GatewayRequestDto {

    @NotBlank(message = "Provider is required (e.g., openai, gemini, anthropic)")
    private String provider;

    @NotBlank(message = "Model is required (e.g., gpt-4o, gemini-1.5-pro)")
    private String model;

    private String systemPrompt;

    @Size(max = 32000, message = "User message cannot exceed 32000 characters")
    private String userMessage;

    @JsonProperty("prompt")
    @Size(max = 32000, message = "Prompt cannot exceed 32000 characters")
    private String prompt;

    private List<MessageDto> messages;

    private Double temperature;
    private Integer maxTokens;
    private boolean stream;

    @NotNull(message = "Department ID is required for budget tracking")
    private UUID departmentId;

    public String getUserMessage() {
        if (userMessage != null && !userMessage.isBlank()) {
            return userMessage;
        }
        return prompt;
    }

    @Data
    public static class MessageDto {
        @NotBlank(message = "Message role is required")
        private String role;

        @NotBlank(message = "Message content is required")
        @Size(max = 32000, message = "Message content cannot exceed 32000 characters")
        private String content;
    }
}
