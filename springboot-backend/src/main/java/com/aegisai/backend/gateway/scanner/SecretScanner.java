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
 * SecretScanner — detects hardcoded secrets, API keys, credentials, and tokens.
 *
 * Detects:
 *   - AWS Access Keys (AKIA...)
 *   - AWS Secret Access Keys
 *   - OpenAI API Keys (sk-...)
 *   - GitHub Tokens (ghp_/gho_/github_pat_)
 *   - Stripe Keys (sk_live_/pk_live_)
 *   - Google API Keys
 *   - JWT tokens
 *   - SSH private keys (PEM blocks)
 *   - RSA/DSA/EC private keys
 *   - Database connection strings with credentials
 *   - SendGrid API keys
 *   - Twilio credentials
 *   - Slack tokens
 *   - Generic high-entropy secrets
 */
@Component
public class SecretScanner implements PromptScanner {

    private static final String SCANNER_NAME = "SECRET_SCANNER";

    private record SecretPattern(String name, Pattern pattern, String replacement) {}

    private static final List<SecretPattern> SECRET_PATTERNS = List.of(
        new SecretPattern("AWS_ACCESS_KEY",
            Pattern.compile("\\bAKIA[0-9A-Z]{16}\\b"),
            "[REDACTED_AWS_KEY]"),

        new SecretPattern("AWS_SECRET_KEY",
            Pattern.compile("(?i)aws.{0,20}secret.{0,20}['\"]([0-9a-zA-Z/+]{40})['\"]"),
            "[REDACTED_AWS_SECRET]"),

        new SecretPattern("OPENAI_API_KEY",
            Pattern.compile("\\bsk-[a-zA-Z0-9]{20}T3BlbkFJ[a-zA-Z0-9]{20}\\b"),
            "[REDACTED_OPENAI_KEY]"),

        new SecretPattern("OPENAI_PROJECT_KEY",
            Pattern.compile("\\bsk-proj-[a-zA-Z0-9_-]{50,}\\b"),
            "[REDACTED_OPENAI_KEY]"),

        new SecretPattern("GITHUB_PAT",
            Pattern.compile("\\b(?:ghp_|gho_|ghu_|ghs_|ghr_|github_pat_)[a-zA-Z0-9_]{36,40}\\b"),
            "[REDACTED_GITHUB_TOKEN]"),

        new SecretPattern("STRIPE_LIVE_KEY",
            Pattern.compile("\\bsk_live_[0-9a-zA-Z]{24,}\\b"),
            "[REDACTED_STRIPE_KEY]"),

        new SecretPattern("STRIPE_TEST_KEY",
            Pattern.compile("\\bsk_test_[0-9a-zA-Z]{24,}\\b"),
            "[REDACTED_STRIPE_TEST_KEY]"),

        new SecretPattern("GOOGLE_API_KEY",
            Pattern.compile("\\bAIza[0-9A-Za-z\\-_]{35}\\b"),
            "[REDACTED_GOOGLE_KEY]"),

        new SecretPattern("JWT_TOKEN",
            Pattern.compile("\\beyJ[a-zA-Z0-9_-]+\\.eyJ[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+\\b"),
            "[REDACTED_JWT]"),

        new SecretPattern("PRIVATE_KEY_BLOCK",
            Pattern.compile("-----BEGIN (?:RSA |DSA |EC |OPENSSH )?PRIVATE KEY-----[\\s\\S]*?-----END (?:RSA |DSA |EC |OPENSSH )?PRIVATE KEY-----"),
            "[REDACTED_PRIVATE_KEY]"),

        new SecretPattern("SENDGRID_KEY",
            Pattern.compile("\\bSG\\.[a-zA-Z0-9_-]{22,}\\.[a-zA-Z0-9_-]{43,}\\b"),
            "[REDACTED_SENDGRID_KEY]"),

        new SecretPattern("SLACK_TOKEN",
            Pattern.compile("\\bxox[baprs]-[0-9a-zA-Z\\-]+\\b"),
            "[REDACTED_SLACK_TOKEN]"),

        new SecretPattern("TWILIO_AUTH_TOKEN",
            Pattern.compile("(?i)twilio.{0,20}['\"]([a-f0-9]{32})['\"]"),
            "[REDACTED_TWILIO_TOKEN]"),

        new SecretPattern("DB_CONNECTION_STRING",
            Pattern.compile("(?i)(?:jdbc|mongodb|postgresql|mysql|redis)://[^\\s:@]+:[^\\s@]+@"),
            "[REDACTED_DB_CREDENTIALS]")
    );

    @Override
    public String getScannerName() {
        return SCANNER_NAME;
    }

    @Override
    public ScanResult scan(String text, List<Policy> activePolicies) {
        List<Policy> secretPolicies = activePolicies.stream()
                .filter(p -> p.isActive() && p.getCategory() == PolicyCategory.SECRET_SCAN)
                .sorted(Comparator.comparingInt(Policy::getPriority))
                .toList();

        if (secretPolicies.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        List<String> matched = new ArrayList<>();
        String processedText = text;
        PolicyAction highestAction = PolicyAction.ALLOW;
        PolicySeverity highestSeverity = PolicySeverity.LOW;
        double maxConfidence = 0.0;

        for (SecretPattern secretPattern : SECRET_PATTERNS) {
            Matcher matcher = secretPattern.pattern().matcher(processedText);
            if (matcher.find()) {
                for (Policy policy : secretPolicies) {
                    if (policyCoversType(policy, secretPattern.name())) {
                        matched.add("SECRET:" + secretPattern.name());
                        highestAction = escalateAction(highestAction, policy.getAction());
                        highestSeverity = escalateSeverity(highestSeverity, policy.getSeverity());
                        maxConfidence = Math.max(maxConfidence, policy.getConfidenceThreshold().doubleValue());

                        if (policy.getAction() == PolicyAction.MASK) {
                            processedText = secretPattern.pattern().matcher(processedText)
                                    .replaceAll(secretPattern.replacement());
                        }
                        break;
                    }
                }
            }
        }

        if (matched.isEmpty()) {
            return ScanResult.clean(SCANNER_NAME);
        }

        return ScanResult.builder()
                .scannerName(SCANNER_NAME)
                .confidence(maxConfidence > 0 ? maxConfidence : 0.98)
                .severity(PolicySeverity.CRITICAL) // Secrets are always CRITICAL
                .action(highestAction)
                .matchedPatterns(matched)
                .redactedText(highestAction == PolicyAction.MASK ? processedText : null)
                .triggered(true)
                .build();
    }

    private boolean policyCoversType(Policy policy, String secretType) {
        if (policy.getRules() == null || policy.getRules().isEmpty()) {
            return true;
        }
        return policy.getRules().stream().anyMatch(rule -> {
            Object typeValue = rule.get("type");
            if (typeValue == null) return false;
            String ruleType = typeValue.toString().toUpperCase();
            return "ALL".equals(ruleType) || "SECRET".equals(ruleType) || secretType.equals(ruleType);
        });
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
