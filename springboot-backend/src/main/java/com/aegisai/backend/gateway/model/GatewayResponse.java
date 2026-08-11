package com.aegisai.backend.gateway.model;

import com.aegisai.backend.domain.enums.PolicyAction;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class GatewayResponse {
    private String responseText;
    private String model;
    private String provider;
    private String finishReason;

    // Token usage
    private int promptTokens;
    private int completionTokens;
    private int totalTokens;

    // Cost
    private BigDecimal costUsd;
    private long latencyMs;

    // Security
    private PolicyAction actionTaken;
    private List<ScanResultSummary> scanResults;
    private List<String> issuesTriggered;
    private boolean blocked;
    private String blockReason;

    @Data
    @Builder
    public static class ScanResultSummary {
        private String scannerName;
        private double confidence;
        private String severity;
        private String action;
        private List<String> matchedPatterns;
    }
}
