package com.policyparse.llm;

public interface LlmClient {
    /**
     * Calls the configured LLM with a system prompt enforcing JSON output and a user prompt
     * carrying the document text. Returns the raw model response (expected to be JSON).
     */
    String completeJson(String systemPrompt, String userPrompt);

    /**
     * Free-form completion for plain-language summaries.
     */
    String complete(String systemPrompt, String userPrompt);
}
