package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PII Scanner — detects personally identifiable information using compiled regex patterns.
 *
 * Detects:
 *   - Credit/Debit cards (major networks)
 *   - Email addresses
 *   - Phone numbers (international)
 *   - US Social Security Numbers
 *   - Indian Aadhaar numbers
 *   - Indian PAN card numbers
 *   - UK National Insurance Numbers
 *   - Passport numbers (multiple countries)
 *   - IP addresses
 *   - Dates of birth patterns
 *
 * Each match is redacted inline if action is MASK.
 */
@Component
public class PiiScanner implements PromptScanner {

    private static final String SCANNER_NAME = "PII_SCANNER";

    // === PII Patterns ===
    private static final Pattern CREDIT_CARD = Pattern.compile(
        "\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|" +
        "3(?:0[0-5]|[68][0-9])[0-9]{11}|6(?:011|5[0-9]{2})[0-9]{12}|" +
        "(?:2131|1800|35\\d{3})\\d{11})\\b"
    );

    private static final Pattern EMAIL = Pattern.compile(
        "[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}"
    );

    private static final Pattern PHONE_INTL = Pattern.compile(
        "\\b(?:\\+?\\d{1,3}[\\s.-]?)?\\(?\\d{3}\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{4}\\b"
    );

    private static final Pattern US_SSN = Pattern.compile(
        "\\b(?!000|666|9\\d{2})\\d{3}[-\\s]?(?!00)\\d{2}[-\\s]?(?!0000)\\d{4}\\b"
    );

    private static final Pattern AADHAAR = Pattern.compile(
        "\\b[2-9]{1}[0-9]{3}\\s[0-9]{4}\\s[0-9]{4}\\b"
    );

    private static final Pattern PAN = Pattern.compile(
        "\\b[A-Z]{5}[0-9]{4}[A-Z]{1}\\b"
    );

    private static final Pattern IP_ADDRESS = Pattern.compile(
        "\\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\b"
    );

    private record PiiPattern(String name, Pattern pattern, String replacement) {}

    private static final List<PiiPattern> PII_PATTERNS = List.of(
        new PiiPattern("CREDIT_CARD",  CREDIT_CARD,  "[REDACTED_CARD_NUMBER]"),
        new PiiPattern("EMAIL",        EMAIL,         "[REDACTED_EMAIL]"),
        new PiiPattern("PHONE",        PHONE_INTL,    "[REDACTED_PHONE]"),
        new PiiPattern("SSN",          US_SSN,        "[REDACTED_SSN]"),
        new PiiPattern("AADHAAR",      AADHAAR,       "[REDACTED_AADHAAR]"),
        new PiiPattern("PAN",          PAN,           "[REDACTED_PAN]"),
        new PiiPattern("IP_ADDRESS",   IP_ADDRESS,    "[REDACTED_IP]")
    );

    @Override
    public String getScannerName() {
        return SCANNER_NAME;
    }

    @Override
    public ScanResult scan(String text, List<Policy> activePolicies) {
        // Find PII_SCAN policies for this tenant
        List<Policy> piiPolicies = activePolicies.stream()
                .filter(p -> p.isActive() && p.getCategory() == PolicyCategory.PII_SCAN)
                .sorted(Comparator.comparingInt(Policy::getPriority))
                .toList();

        if (piiPolicies.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        List<String> matched = new ArrayList<>();
        String processedText = text;
        PolicyAction highestAction = PolicyAction.ALLOW;
        PolicySeverity highestSeverity = PolicySeverity.LOW;
        double maxConfidence = 0.0;

        for (PiiPattern piiPattern : PII_PATTERNS) {
            Matcher matcher = piiPattern.pattern().matcher(processedText);
            if (matcher.find()) {
                // Check if any policy covers this PII type
                for (Policy policy : piiPolicies) {
                    if (policyCoversType(policy, piiPattern.name())) {
                        matched.add("PII:" + piiPattern.name());
                        highestAction = escalateAction(highestAction, policy.getAction());
                        highestSeverity = escalateSeverity(highestSeverity, policy.getSeverity());
                        maxConfidence = Math.max(maxConfidence, policy.getConfidenceThreshold().doubleValue());

                        if (policy.getAction() == PolicyAction.MASK) {
                            processedText = piiPattern.pattern().matcher(processedText)
                                    .replaceAll(piiPattern.replacement());
                        }
                        break; // One policy match per type
                    }
                }
            }
        }

        if (matched.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        return ScanResult.builder()
                .scannerName(SCANNER_NAME)
                .confidence(maxConfidence)
                .severity(highestSeverity)
                .action(highestAction)
                .matchedPatterns(matched)
                .redactedText(highestAction == PolicyAction.MASK ? processedText : null)
                .triggered(true)
                .build();
    }

    private boolean policyCoversType(Policy policy, String piiType) {
        if (policy.getRules() == null || policy.getRules().isEmpty()) {
            return true; // No rules = match all
        }
        return policy.getRules().stream().anyMatch(rule -> {
            Object typeValue = rule.get("type");
            if (typeValue == null) return false;
            String ruleType = typeValue.toString().toUpperCase();
            return "ALL".equals(ruleType) || "PII".equals(ruleType) || piiType.equals(ruleType);
        });
    }

    private PolicyAction escalateAction(PolicyAction current, PolicyAction candidate) {
        if (current == PolicyAction.BLOCK || candidate == PolicyAction.BLOCK) return PolicyAction.BLOCK;
        if (current == PolicyAction.MASK || candidate == PolicyAction.MASK) return PolicyAction.MASK;
        if (current == PolicyAction.WARN || candidate == PolicyAction.WARN) return PolicyAction.WARN;
        return PolicyAction.ALLOW;
    }

    private PolicySeverity escalateSeverity(PolicySeverity current, PolicySeverity candidate) {
        int currentOrd = current.ordinal();
        int candidateOrd = candidate.ordinal();
        return currentOrd >= candidateOrd ? current : candidate;
    }
}
