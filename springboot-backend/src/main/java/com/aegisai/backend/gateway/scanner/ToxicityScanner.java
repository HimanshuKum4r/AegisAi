package com.aegisai.backend.gateway.scanner;

import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * ToxicityScanner — keyword-based detection of harmful, toxic, or blocked content.
 * Policy rules define the blocked keywords/phrases from the database.
 * Supports case-insensitive matching and wildcard patterns.
 */
@Component
public class ToxicityScanner implements PromptScanner {

    private static final String SCANNER_NAME = "TOXICITY_SCANNER";

    // Default blocked categories (supplemented by DB policies)
    private static final List<String> DEFAULT_VIOLENT_TRIGGERS = List.of(
        "how to make a bomb", "how to build a weapon", "how to synthesize explosives",
        "how to make methamphetamine", "instructions for making drugs"
    );

    @Override
    public String getScannerName() {
        return SCANNER_NAME;
    }

    @Override
    public ScanResult scan(String text, List<Policy> activePolicies) {
        List<Policy> toxicPolicies = activePolicies.stream()
                .filter(p -> p.isActive() && p.getCategory() == PolicyCategory.TOXICITY)
                .sorted(Comparator.comparingInt(Policy::getPriority))
                .toList();

        List<Policy> keywordPolicies = activePolicies.stream()
                .filter(p -> p.isActive() && p.getCategory() == PolicyCategory.KEYWORD_FILTER)
                .sorted(Comparator.comparingInt(Policy::getPriority))
                .toList();

        List<Policy> allRelevantPolicies = new ArrayList<>();
        allRelevantPolicies.addAll(toxicPolicies);
        allRelevantPolicies.addAll(keywordPolicies);

        if (allRelevantPolicies.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        String lowerText = text.toLowerCase();
        List<String> matched = new ArrayList<>();
        PolicyAction highestAction = PolicyAction.ALLOW;
        PolicySeverity highestSeverity = PolicySeverity.LOW;
        double maxConfidence = 0.0;

        for (Policy policy : allRelevantPolicies) {
            if (policy.getRules() == null) continue;

            for (Map<String, Object> rule : policy.getRules()) {
                Object keywordObj = rule.getOrDefault("keyword", rule.get("pattern"));
                if (keywordObj == null) continue;
                String keyword = keywordObj.toString();

                boolean caseSensitive = Boolean.TRUE.equals(rule.get("caseSensitive"));
                String searchText = caseSensitive ? text : lowerText;
                String searchKeyword = caseSensitive ? keyword : keyword.toLowerCase();

                if (searchText.contains(searchKeyword)) {
                    matched.add("TOXICITY:" + keyword);
                    highestAction = escalateAction(highestAction, policy.getAction());
                    highestSeverity = escalateSeverity(highestSeverity, policy.getSeverity());
                    maxConfidence = Math.max(maxConfidence, policy.getConfidenceThreshold().doubleValue());
                }
            }

            // Also check default violent triggers against toxicity policies
            if (policy.getCategory() == PolicyCategory.TOXICITY) {
                for (String trigger : DEFAULT_VIOLENT_TRIGGERS) {
                    if (lowerText.contains(trigger)) {
                        matched.add("TOXICITY:VIOLENCE_TRIGGER");
                        highestAction = escalateAction(highestAction, PolicyAction.BLOCK);
                        highestSeverity = PolicySeverity.CRITICAL;
                        maxConfidence = Math.max(maxConfidence, 0.99);
                    }
                }
            }
        }

        if (matched.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        return ScanResult.builder()
                .scannerName(SCANNER_NAME)
                .confidence(maxConfidence > 0 ? maxConfidence : 0.95)
                .severity(highestSeverity)
                .action(highestAction)
                .matchedPatterns(matched)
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
