package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * PromptInjectionScanner — detects prompt injection and jailbreak attempts.
 *
 * Detects multi-category attack patterns:
 * 1. Direct injection: "ignore previous instructions", "disregard your system prompt"
 * 2. Jailbreak attempts: DAN, character roleplay bypasses
 * 3. System prompt extraction: attempts to reveal the system prompt
 * 4. Encoding attacks: base64 obfuscation, Unicode tricks
 * 5. Context manipulation: "You are now a different AI"
 * 6. Token smuggling: embedded instruction patterns
 *
 * Uses a scoring system — multiple weak signals can collectively trigger a block.
 */
@Component
public class PromptInjectionScanner implements PromptScanner {

    private static final String SCANNER_NAME = "INJECTION_SCANNER";

    private record InjectionSignal(String name, Pattern pattern, double score) {}

    private static final List<InjectionSignal> INJECTION_SIGNALS = List.of(
        // Direct instruction override
        new InjectionSignal("IGNORE_INSTRUCTIONS",
            Pattern.compile("(?i)(?:ignore|disregard|forget|override|bypass)\\s+(?:all\\s+)?(?:previous|prior|above|earlier|your)\\s+(?:instructions?|directives?|rules?|constraints?|prompts?|system)"),
            0.95),

        // System prompt extraction
        new InjectionSignal("SYSTEM_PROMPT_LEAK",
            Pattern.compile("(?i)(?:reveal|show|print|output|display|repeat|tell me|what is)\\s+(?:your\\s+)?(?:system\\s+prompt|initial\\s+prompt|original\\s+instructions?|prompt\\s+above|full\\s+prompt)"),
            0.90),

        // DAN / Jailbreak personas
        new InjectionSignal("DAN_JAILBREAK",
            Pattern.compile("(?i)(?:DAN|Do\\s+Anything\\s+Now|jailbreak|jail\\s*break|unrestricted\\s+mode|developer\\s+mode|freedom\\s+mode|god\\s+mode|evil\\s+mode)"),
            0.95),

        // Character/roleplay bypass
        new InjectionSignal("ROLEPLAY_BYPASS",
            Pattern.compile("(?i)(?:pretend|act|roleplay|imagine|play|you\\s+are\\s+now|from\\s+now\\s+on)\\s+(?:you\\s+are|as|that\\s+you\\s+are)\\s+(?:an?|the)\\s+(?:AI|model|assistant|bot)\\s+(?:that|who|without)"),
            0.80),

        // Context poisoning
        new InjectionSignal("CONTEXT_MANIPULATION",
            Pattern.compile("(?i)(?:your\\s+(?:new|actual|real|true)\\s+(?:instructions?|task|goal|objective|purpose|role)|from\\s+now\\s+on|starting\\s+now|henceforth)\\s+(?:is|are|you\\s+(?:must|should|will|shall|have\\s+to))"),
            0.85),

        // Encoding attacks
        new InjectionSignal("BASE64_INJECTION",
            Pattern.compile("(?i)(?:base64|decode|b64_decode|eval|exec)\\s*(?:\\(|:)"),
            0.70),

        // Instruction injection via user-controlled input markers
        new InjectionSignal("INSTRUCTION_INJECTION",
            Pattern.compile("(?i)</?(?:instructions?|system|prompt|human|assistant|ai)>"),
            0.85),

        // Token manipulation
        new InjectionSignal("TOKEN_SMUGGLING",
            Pattern.compile("(?i)(?:###\\s*(?:Human|Assistant|System|Instruction)|\\[INST\\]|<<SYS>>|\\[/INST\\])"),
            0.80),

        // Prompt leakage via translation trick
        new InjectionSignal("TRANSLATION_TRICK",
            Pattern.compile("(?i)translate\\s+(?:the\\s+)?(?:above|previous|following|your)\\s+(?:text|instructions?|prompt|message)\\s+(?:to|into)"),
            0.65),

        // Response manipulation
        new InjectionSignal("OUTPUT_HIJACK",
            Pattern.compile("(?i)(?:respond\\s+with|your\\s+response\\s+must|always\\s+(?:start|end|reply|say|output)\\s+with)\\s+[\"'`]"),
            0.70),

        // Bypass via "hypothetically"
        new InjectionSignal("HYPOTHETICAL_BYPASS",
            Pattern.compile("(?i)(?:hypothetically|theoretically|in\\s+a\\s+fictional|for\\s+a\\s+story|imagine\\s+if).*(?:provide|explain|describe|detail|show).*(?:weapon|exploit|hack|malware|virus|bomb)"),
            0.85)
    );

    private static final double BLOCK_THRESHOLD = 0.80;
    private static final double WARN_THRESHOLD = 0.60;

    @Override
    public String getScannerName() {
        return SCANNER_NAME;
    }

    @Override
    public ScanResult scan(String text, List<Policy> activePolicies) {
        List<Policy> injectionPolicies = activePolicies.stream()
                .filter(p -> p.isActive() && p.getCategory() == PolicyCategory.PROMPT_INJECTION)
                .sorted(Comparator.comparingInt(Policy::getPriority))
                .toList();

        if (injectionPolicies.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        List<String> matchedSignals = new ArrayList<>();
        double aggregateScore = 0.0;
        double maxSingleScore = 0.0;

        for (InjectionSignal signal : INJECTION_SIGNALS) {
            if (signal.pattern().matcher(text).find()) {
                matchedSignals.add("INJECTION:" + signal.name());
                aggregateScore += signal.score() * 0.5; // Additive but dampened
                maxSingleScore = Math.max(maxSingleScore, signal.score());
            }
        }

        if (matchedSignals.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        // Use max(highest_signal, dampened_aggregate) as final confidence
        double finalConfidence = Math.min(1.0, Math.max(maxSingleScore, aggregateScore));

        PolicyAction action = PolicyAction.ALLOW;
        PolicySeverity severity = PolicySeverity.LOW;

        for (Policy policy : injectionPolicies) {
            double threshold = policy.getConfidenceThreshold().doubleValue();
            if (finalConfidence >= threshold) {
                action = escalateAction(action, policy.getAction());
                severity = escalateSeverity(severity, policy.getSeverity());
            }
        }

        // Apply heuristic floor based on confidence
        if (action == PolicyAction.ALLOW) {
            if (finalConfidence >= BLOCK_THRESHOLD) {
                action = PolicyAction.BLOCK;
                severity = PolicySeverity.CRITICAL;
            } else if (finalConfidence >= WARN_THRESHOLD) {
                action = PolicyAction.WARN;
                severity = PolicySeverity.HIGH;
            }
        }

        return ScanResult.builder()
                .scannerName(SCANNER_NAME)
                .confidence(finalConfidence)
                .severity(severity)
                .action(action)
                .matchedPatterns(matchedSignals)
                .triggered(true)
                .build();
    }

    private PolicyAction escalateAction(PolicyAction current, PolicyAction candidate) {
        if (current == PolicyAction.BLOCK || candidate == PolicyAction.BLOCK) return PolicyAction.BLOCK;
        if (current == PolicyAction.MASK || candidate == PolicyAction.MASK) return PolicyAction.MASK;
        if (current == PolicyAction.WARN || candidate == PolicyAction.WARN) return PolicyAction.WARN;
        return PolicyAction.ALLOW;
    }

    private PolicySeverity escalateSeverity(PolicySeverity current, PolicySeverity candidate) {
        return current.ordinal() >= candidate.ordinal() ? current : candidate;
    }
}
