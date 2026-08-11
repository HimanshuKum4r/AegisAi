package com.aegisai.backend.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Centralized pricing service for all LLM provider cost calculations.
 * Pricing is per 1M tokens (USD).
 *
 * All providers reference this single source of truth instead of
 * maintaining their own duplicated pricing constants.
 */
@Service
@Slf4j
public class PricingService {

    private static final int COST_SCALE = 8;

    private static final Map<String, ModelPricing> PRICING = Map.ofEntries(
            // OpenAI
            Map.entry("openai:gpt-4o", new ModelPricing(5.00, 15.00)),
            Map.entry("openai:gpt-4o-mini", new ModelPricing(0.15, 0.60)),
            Map.entry("openai:gpt-4-turbo", new ModelPricing(10.00, 30.00)),
            Map.entry("openai:gpt-4", new ModelPricing(30.00, 60.00)),
            Map.entry("openai:gpt-3.5-turbo", new ModelPricing(0.50, 1.50)),

            // Anthropic
            Map.entry("anthropic:claude-3-5-sonnet", new ModelPricing(3.00, 15.00)),
            Map.entry("anthropic:claude-3-opus", new ModelPricing(15.00, 75.00)),
            Map.entry("anthropic:claude-3-haiku", new ModelPricing(0.25, 1.25)),

            // Gemini
            Map.entry("gemini:gemini-1.5-pro", new ModelPricing(3.50, 10.50)),
            Map.entry("gemini:gemini-1.5-flash", new ModelPricing(0.075, 0.30)),
            Map.entry("gemini:gemini-2.0-flash", new ModelPricing(0.10, 0.40))
    );

    // Fallback pricing for unknown models per provider
    private static final Map<String, ModelPricing> PROVIDER_DEFAULTS = Map.of(
            "openai", new ModelPricing(0.50, 1.50),      // GPT-3.5 tier
            "anthropic", new ModelPricing(3.00, 15.00),   // Sonnet tier
            "gemini", new ModelPricing(0.075, 0.30),      // Flash tier
            "ollama", new ModelPricing(0.0, 0.0)          // Local — no cost
    );

    /**
     * Calculate the cost of a request given the provider, model, and token counts.
     *
     * @param provider       the LLM provider name (case-insensitive)
     * @param model          the model identifier
     * @param promptTokens   number of input/prompt tokens
     * @param completionTokens number of output/completion tokens
     * @return cost in USD as BigDecimal with 8 decimal places
     */
    public BigDecimal calculateCost(String provider, String model, int promptTokens, int completionTokens) {
        ModelPricing pricing = resolvePricing(provider, model);
        double inputCost = promptTokens * pricing.inputPricePerMillion() / 1_000_000.0;
        double outputCost = completionTokens * pricing.outputPricePerMillion() / 1_000_000.0;
        return BigDecimal.valueOf(inputCost + outputCost)
                .setScale(COST_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Estimate the worst-case cost for a request before it is made.
     * Uses the configured maxTokens as the estimated completion tokens.
     *
     * @param provider    the LLM provider name
     * @param model       the model identifier
     * @param promptTokens estimated prompt tokens (e.g., from character count / 4)
     * @param maxTokens   the configured maximum completion tokens
     * @return estimated maximum cost in USD
     */
    public BigDecimal estimateMaxCost(String provider, String model, int promptTokens, int maxTokens) {
        return calculateCost(provider, model, promptTokens, maxTokens);
    }

    private ModelPricing resolvePricing(String provider, String model) {
        if (provider == null || model == null) {
            return ModelPricing.ZERO;
        }
        String key = provider.toLowerCase() + ":" + model.toLowerCase();
        ModelPricing exact = PRICING.get(key);
        if (exact != null) {
            return exact;
        }

        // Try partial model match (e.g., "gpt-4o-2024-05-13" matches "openai:gpt-4o")
        String providerLower = provider.toLowerCase();
        String modelLower = model.toLowerCase();
        // Sort by model name length descending to prefer longest match
        String bestKey = null;
        int bestLen = 0;
        for (String pricingKey : PRICING.keySet()) {
            String[] parts = pricingKey.split(":");
            if (parts[0].equals(providerLower) && modelLower.contains(parts[1]) && parts[1].length() > bestLen) {
                bestKey = pricingKey;
                bestLen = parts[1].length();
            }
        }
        if (bestKey != null) {
            return PRICING.get(bestKey);
        }

        // Fall back to provider default
        ModelPricing fallback = PROVIDER_DEFAULTS.getOrDefault(providerLower, ModelPricing.ZERO);
        log.debug("Using fallback pricing for provider={}, model={}: input=${}/1M, output=${}/1M",
                provider, model, fallback.inputPricePerMillion(), fallback.outputPricePerMillion());
        return fallback;
    }

    record ModelPricing(double inputPricePerMillion, double outputPricePerMillion) {
        static final ModelPricing ZERO = new ModelPricing(0.0, 0.0);
    }
}
