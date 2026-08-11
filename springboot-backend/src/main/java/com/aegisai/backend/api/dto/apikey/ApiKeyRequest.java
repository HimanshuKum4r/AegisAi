package com.aegisai.backend.api.dto.apikey;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.UUID;

@Data
public class ApiKeyRequest {

    @NotBlank(message = "Name is required")
    private String name;

    private UUID departmentId;

    private int rateLimitRpm = 60;
}
