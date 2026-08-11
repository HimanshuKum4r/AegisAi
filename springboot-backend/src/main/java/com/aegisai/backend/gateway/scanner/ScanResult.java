package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicySeverity;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Immutable result from a single scanner.
 */
@Data
@Builder
public class ScanResult {
    private final String scannerName;
    private final double confidence;       // 0.0 to 1.0
    private final PolicySeverity severity;
    private final PolicyAction action;
    private final List<String> matchedPatterns;
    private final String redactedText;     // text after masking (null if not masked)
    private final boolean triggered;       // true if scanner found something

    public static ScanResult clean(String scannerName) {
        return ScanResult.builder()
                .scannerName(scannerName)
                .confidence(0.0)
                .severity(PolicySeverity.LOW)
                .action(PolicyAction.ALLOW)
                .matchedPatterns(List.of())
                .triggered(false)
                .build();
    }
}
