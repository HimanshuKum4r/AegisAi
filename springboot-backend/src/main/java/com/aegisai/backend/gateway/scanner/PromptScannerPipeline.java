package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicySeverity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * PromptScannerPipeline — orchestrates all scanners in order.
 *
 * Pipeline order (by risk priority):
 * 1. SecretScanner     — highest risk, detect before anything else
 * 2. PiiScanner        — mask/block PII before forwarding
 * 3. PromptInjection   — catch jailbreaks
 * 4. ToxicityScanner   — keyword blocks
 *
 * The pipeline:
 * - Accumulates all scan results
 * - Determines the FINAL action (highest severity wins)
 * - Returns both the action and the processed (possibly redacted) text
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PromptScannerPipeline {

    private final SecretScanner secretScanner;
    private final PiiScanner piiScanner;
    private final PromptInjectionScanner injectionScanner;
    private final ToxicityScanner toxicityScanner;

    public record PipelineResult(
        String processedText,
        PolicyAction finalAction,
        PolicySeverity finalSeverity,
        double finalConfidence,
        List<ScanResult> scanResults,
        List<String> allIssues,
        boolean hasSecrets,
        boolean hasPii,
        boolean hasInjection
    ) {}

    public PipelineResult scan(String text, List<Policy> activePolicies) {
        String currentText = text;
        List<ScanResult> allResults = new ArrayList<>();
        PolicyAction highestAction = PolicyAction.ALLOW;
        PolicySeverity highestSeverity = PolicySeverity.LOW;
        double highestConfidence = 0.0;
        boolean hasSecrets = false;
        boolean hasPii = false;
        boolean hasInjection = false;

        // === 1. Secret Scanner ===
        ScanResult secretResult = secretScanner.scan(currentText, activePolicies);
        allResults.add(secretResult);
        if (secretResult.isTriggered()) {
            hasSecrets = true;
            highestAction = escalate(highestAction, secretResult.getAction());
            highestSeverity = escalateSeverity(highestSeverity, secretResult.getSeverity());
            highestConfidence = Math.max(highestConfidence, secretResult.getConfidence());
            if (secretResult.getRedactedText() != null) {
                currentText = secretResult.getRedactedText();
            }
        }

        // === 2. PII Scanner ===
        ScanResult piiResult = piiScanner.scan(currentText, activePolicies);
        allResults.add(piiResult);
        if (piiResult.isTriggered()) {
            hasPii = true;
            highestAction = escalate(highestAction, piiResult.getAction());
            highestSeverity = escalateSeverity(highestSeverity, piiResult.getSeverity());
            highestConfidence = Math.max(highestConfidence, piiResult.getConfidence());
            if (piiResult.getRedactedText() != null) {
                currentText = piiResult.getRedactedText();
            }
        }

        // Short-circuit: if already blocked, skip remaining scanners
        if (highestAction == PolicyAction.BLOCK) {
            log.debug("Pipeline short-circuited at BLOCK after secret/PII scan");
            return buildResult(currentText, highestAction, highestSeverity, highestConfidence,
                    allResults, hasSecrets, hasPii, false);
        }

        // === 3. Prompt Injection Scanner ===
        ScanResult injectionResult = injectionScanner.scan(currentText, activePolicies);
        allResults.add(injectionResult);
        if (injectionResult.isTriggered()) {
            hasInjection = true;
            highestAction = escalate(highestAction, injectionResult.getAction());
            highestSeverity = escalateSeverity(highestSeverity, injectionResult.getSeverity());
            highestConfidence = Math.max(highestConfidence, injectionResult.getConfidence());
        }

        // === 4. Toxicity Scanner ===
        ScanResult toxicResult = toxicityScanner.scan(currentText, activePolicies);
        allResults.add(toxicResult);
        if (toxicResult.isTriggered()) {
            highestAction = escalate(highestAction, toxicResult.getAction());
            highestSeverity = escalateSeverity(highestSeverity, toxicResult.getSeverity());
            highestConfidence = Math.max(highestConfidence, toxicResult.getConfidence());
        }

        return buildResult(currentText, highestAction, highestSeverity, highestConfidence,
                allResults, hasSecrets, hasPii, hasInjection);
    }

    private PipelineResult buildResult(String text, PolicyAction action, PolicySeverity severity,
            double confidence, List<ScanResult> results, boolean secrets, boolean pii, boolean injection) {
        List<String> issues = results.stream()
                .filter(ScanResult::isTriggered)
                .flatMap(r -> r.getMatchedPatterns().stream())
                .toList();
        return new PipelineResult(text, action, severity, confidence, results, issues, secrets, pii, injection);
    }

    private PolicyAction escalate(PolicyAction current, PolicyAction candidate) {
        if (current == PolicyAction.BLOCK || candidate == PolicyAction.BLOCK) return PolicyAction.BLOCK;
        if (current == PolicyAction.MASK || candidate == PolicyAction.MASK) return PolicyAction.MASK;
        if (current == PolicyAction.WARN || candidate == PolicyAction.WARN) return PolicyAction.WARN;
        if (current == PolicyAction.AUDIT || candidate == PolicyAction.AUDIT) return PolicyAction.AUDIT;
        return PolicyAction.ALLOW;
    }

    private PolicySeverity escalateSeverity(PolicySeverity current, PolicySeverity candidate) {
        return current.ordinal() >= candidate.ordinal() ? current : candidate;
    }
}
