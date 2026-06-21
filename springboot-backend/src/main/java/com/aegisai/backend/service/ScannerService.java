package com.aegisai.backend.service;

import com.aegisai.backend.model.Policy;
import com.aegisai.backend.model.PolicyAction;
import com.aegisai.backend.model.PolicyType;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ScannerService {

    public static class ScanResult {
        public String processedText;
        public PolicyAction finalAction;
        public List<String> issuesTriggered;
        public boolean hasPii;
        public boolean hasSecrets;

        public ScanResult(String processedText, PolicyAction finalAction, List<String> issuesTriggered, boolean hasPii, boolean hasSecrets) {
            this.processedText = processedText;
            this.finalAction = finalAction;
            this.issuesTriggered = issuesTriggered;
            this.hasPii = hasPii;
            this.hasSecrets = hasSecrets;
        }
    }

    
    private static final Pattern CREDIT_CARD_REGEX = Pattern.compile("\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|3(?:0[0-5]|[68][0-9])[0-9]{11}|6(?:011|5[0-9]{2})[0-9]{12}|(?:2131|1800|35\\d{3})\\d{11})\\b");
    private static final Pattern EMAIL_REGEX = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern PHONE_REGEX = Pattern.compile("\\b(?:\\+?\\d{1,3}[- .]?)?\\(?[0-9]{3}\\)?[- .]?[0-9]{3}[- .]?[0-9]{4}\\b");
    private static final Pattern PAN_REGEX = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]{1}\\b");
    private static final Pattern AADHAR_REGEX = Pattern.compile("\\b[2-9]{1}[0-9]{3}\\s[0-9]{4}\\s[0-9]{4}\\b");

    private static final Pattern AWS_KEY_REGEX = Pattern.compile("AKIA[0-9A-Z]{16}");
    private static final Pattern STRIPE_KEY_REGEX = Pattern.compile("stripe_live_[0-9a-zA-Z]{24}");
    private static final Pattern OPENAI_KEY_REGEX = Pattern.compile("stripe-[a-zA-Z0-9]{48}");
    private static final Pattern GITHUB_TOKEN_REGEX = Pattern.compile("(?:ghp_|github_pat_)[a-zA-Z0-9_]{36,40}");
    private static final Pattern PRIVATE_KEY_REGEX = Pattern.compile("-----BEGIN [A-Z ]+ PRIVATE KEY-----");

    public ScanResult scanPrompt(String text, List<Policy> activePolicies) {
        String currentText = text;
        PolicyAction highestAction = PolicyAction.ALLOW;
        List<String> issues = new ArrayList<>();
        boolean piiTriggered = false;
        boolean secretTriggered = false;

        for (Policy policy : activePolicies) {
            if (!policy.isActive()) continue;

            List<String> rulesEvaluated = policy.getRules();
            
            if (policy.getType() == PolicyType.PII_SCAN) {
                // Check Credit Card
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Credit Card") || r.equalsIgnoreCase("PII"))) {
                    Matcher matcher = CREDIT_CARD_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        piiTriggered = true;
                        issues.add("PII:Credit Card");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_CREDIT_CARD]");
                        }
                    }
                }
               
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Email") || r.equalsIgnoreCase("PII"))) {
                    Matcher matcher = EMAIL_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        piiTriggered = true;
                        issues.add("PII:Email");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_EMAIL]");
                        }
                    }
                }
               
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Phone") || r.equalsIgnoreCase("PII"))) {
                    Matcher matcher = PHONE_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        piiTriggered = true;
                        issues.add("PII:Phone Number");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_PHONE]");
                        }
                    }
                }
             
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("PAN") || r.equalsIgnoreCase("Indian Tax") || r.equalsIgnoreCase("PII"))) {
                    Matcher matcher = PAN_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        piiTriggered = true;
                        issues.add("PII:PAN Card");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_PAN_CARD]");
                        }
                    }
                }
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Aadhar") || r.equalsIgnoreCase("National ID") || r.equalsIgnoreCase("PII"))) {
                    Matcher matcher = AADHAR_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        piiTriggered = true;
                        issues.add("PII:Aadhar Number");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_AADHAR]");
                        }
                    }
                }
            } else if (policy.getType() == PolicyType.SECRET_SCAN) {
                // Check AWS key
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("AWS Keys") || r.equalsIgnoreCase("Credentials") || r.equalsIgnoreCase("Secret"))) {
                    Matcher matcher = AWS_KEY_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        secretTriggered = true;
                        issues.add("SECRET:AWS Access Key");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_AWS_KEY]");
                        }
                    }
                }
                // Stripe Key
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Stripe Keys") || r.equalsIgnoreCase("Security Token") || r.equalsIgnoreCase("Secret"))) {
                    Matcher matcher = STRIPE_KEY_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        secretTriggered = true;
                        issues.add("SECRET:Stripe Secret Key");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_STRIPE_KEY]");
                        }
                    }
                }
                // OpenAI tokens
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("OpenAI Token") || r.equalsIgnoreCase("Secret"))) {
                    Matcher matcher = OPENAI_KEY_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        secretTriggered = true;
                        issues.add("SECRET:OpenAI API Key");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_OPENAI_KEY]");
                        }
                    }
                }
                // Github key
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Github Token") || r.equalsIgnoreCase("Credentials"))) {
                    Matcher matcher = GITHUB_TOKEN_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        secretTriggered = true;
                        issues.add("SECRET:GitHub Access Token");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_GITHUB_TOKEN]");
                        }
                    }
                }
                // SSH Private key blocks
                if (rulesEvaluated.stream().anyMatch(r -> r.equalsIgnoreCase("Private Keys") || r.equalsIgnoreCase("Keys"))) {
                    Matcher matcher = PRIVATE_KEY_REGEX.matcher(currentText);
                    if (matcher.find()) {
                        secretTriggered = true;
                        issues.add("SECRET:Private Key Block");
                        highestAction = getHighestAction(highestAction, policy.getAction());
                        if (policy.getAction() == PolicyAction.MASK) {
                            currentText = matcher.replaceAll("[REDACTED_RSA_PRIVATE_KEY]");
                        }
                    }
                }
            }
        }

        return new ScanResult(currentText, highestAction, issues, piiTriggered, secretTriggered);
    }

    private PolicyAction getHighestAction(PolicyAction current, PolicyAction candidate) {
        if (current == PolicyAction.BLOCK) return PolicyAction.BLOCK;
        if (candidate == PolicyAction.BLOCK) return PolicyAction.BLOCK;
        if (current == PolicyAction.MASK) return PolicyAction.MASK;
        if (candidate == PolicyAction.MASK) return PolicyAction.MASK;
        return PolicyAction.ALLOW;
    }
}
