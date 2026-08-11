package com.aegisai.backend.api.dto.apikey;

import com.aegisai.backend.domain.entity.ApiKey;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiKeyResponse {
    private ApiKey apiKey;
    private String rawKey; // Only populated on creation
}
