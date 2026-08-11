package com.aegisai.backend.api.dto.telemetry;

import com.aegisai.backend.domain.enums.PolicyAction;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TelemetryLogDto {

    private String id;
    private Instant timestamp;
    private String provider;
    private String model;
    private int promptTokens;
    private int completionTokens;
    private int totalTokens;
    private BigDecimal costUsd;
    private long latencyMs;
    private PolicyAction actionTaken;
    private boolean hasPii;
    private boolean hasSecrets;
    private boolean hasInjection;
    private String[] issuesTriggered;
    private String userEmail;
    private String departmentName;
}
