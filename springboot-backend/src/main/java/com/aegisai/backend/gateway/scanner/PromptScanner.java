package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.entity.Policy;

import java.util.List;

/**
 * Scanner interface that all prompt/output scanners must implement.
 */
public interface PromptScanner {

    String getScannerName();

    /**
     * Scans the given text against the provided active policies.
     *
     * @param text           the text to scan (prompt or response)
     * @param activePolicies active policies for the tenant
     * @return ScanResult with action, severity, confidence, and matched patterns
     */
    ScanResult scan(String text, List<Policy> activePolicies);
}
