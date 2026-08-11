package com.aegisai.backend.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PricingServiceTest {

    private final PricingService pricingService = new PricingService();

    @Test
    void calculateCost_openaiGpt4o() {
        BigDecimal cost = pricingService.calculateCost("openai", "gpt-4o", 1000, 500);
        // GPT-4o: $5.00/1M input, $15.00/1M output
        // Input:  1000 * 5.00 / 1_000_000 = 0.005
        // Output:  500 * 15.00 / 1_000_000 = 0.0075
        // Total: 0.0125
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.01250000"));
    }

    @Test
    void calculateCost_openaiGpt4oMini() {
        BigDecimal cost = pricingService.calculateCost("openai", "gpt-4o-mini", 1000, 500);
        // GPT-4o-mini: $0.15/1M input, $0.60/1M output
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.00045000"));
    }

    @Test
    void calculateCost_anthropicClaude35Sonnet() {
        BigDecimal cost = pricingService.calculateCost("anthropic", "claude-3-5-sonnet", 1000, 500);
        // Claude 3.5 Sonnet: $3.00/1M input, $15.00/1M output
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.01050000"));
    }

    @Test
    void calculateCost_anthropicClaude3Opus() {
        BigDecimal cost = pricingService.calculateCost("anthropic", "claude-3-opus", 1000, 500);
        // Claude 3 Opus: $15.00/1M input, $75.00/1M output
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.05250000"));
    }

    @Test
    void calculateCost_geminiFlash() {
        BigDecimal cost = pricingService.calculateCost("gemini", "gemini-1.5-flash", 1000, 500);
        // Gemini Flash: $0.075/1M input, $0.30/1M output
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.00022500"));
    }

    @Test
    void calculateCost_geminiPro() {
        BigDecimal cost = pricingService.calculateCost("gemini", "gemini-1.5-pro", 1000, 500);
        // Gemini Pro: $3.50/1M input, $10.50/1M output
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.00875000"));
    }

    @Test
    void calculateCost_ollamaLocal_returnsZero() {
        BigDecimal cost = pricingService.calculateCost("ollama", "llama3", 1000, 500);
        assertThat(cost).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void calculateCost_unknownProvider_returnsZero() {
        BigDecimal cost = pricingService.calculateCost("unknown", "model-x", 1000, 500);
        assertThat(cost).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void calculateCost_unknownModel_usesProviderDefault() {
        BigDecimal cost = pricingService.calculateCost("openai", "unknown-model", 1000000, 0);
        // Fallback to GPT-3.5 pricing: $0.50/1M input
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.50000000"));
    }

    @Test
    void calculateCost_zeroTokens_returnsZero() {
        BigDecimal cost = pricingService.calculateCost("openai", "gpt-4o", 0, 0);
        assertThat(cost).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void estimateMaxCost_shouldUseMaxTokensAsCompletion() {
        BigDecimal estimate = pricingService.estimateMaxCost("openai", "gpt-4o", 100, 4096);
        // GPT-4o: $5.00/1M input, $15.00/1M output
        // Input:  100 * 5.00 / 1_000_000 = 0.0005
        // Output: 4096 * 15.00 / 1_000_000 = 0.06144
        // Total: 0.06194
        assertThat(estimate).isEqualByComparingTo(new BigDecimal("0.06194000"));
    }

    @Test
    void calculateCost_modelWithPartialMatch() {
        // "gpt-4o-2024-05-13" should match "gpt-4o"
        BigDecimal cost = pricingService.calculateCost("openai", "gpt-4o-2024-05-13", 1000, 500);
        assertThat(cost).isEqualByComparingTo(new BigDecimal("0.01250000"));
    }

    @Test
    void calculateCost_nullProvider_returnsZero() {
        BigDecimal cost = pricingService.calculateCost(null, "gpt-4o", 1000, 500);
        assertThat(cost).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void calculateCost_nullModel_returnsZero() {
        BigDecimal cost = pricingService.calculateCost("openai", null, 1000, 500);
        assertThat(cost).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
