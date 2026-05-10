package com.policyparse.llm;

/**
 * Fallback used when no API key is configured. Returns minimal JSON / canned text so that
 * the rest of the pipeline (DB persistence, search indexing, comparison) can still be
 * exercised in development without a paid API key.
 */
public class StubLlmClient implements LlmClient {

    @Override
    public String completeJson(String systemPrompt, String userPrompt) {
        return "{\"insurer\":null,\"productName\":null,\"policyType\":null," +
                "\"coverageAmount\":null,\"annualPremium\":null,\"currency\":\"INR\"," +
                "\"claimRatio\":null,\"waitingPeriodDays\":null," +
                "\"exclusions\":[],\"subLimits\":[]}";
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        return "LLM not configured. Set OPENAI_API_KEY or ANTHROPIC_API_KEY to generate summaries.";
    }
}
