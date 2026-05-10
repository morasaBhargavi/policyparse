package com.policyparse.llm;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PolicyExtractionService {

    private static final Logger log = LoggerFactory.getLogger(PolicyExtractionService.class);
    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*([\\s\\S]*?)```");

    private final LlmClient llm;
    private final ObjectMapper mapper;

    public PolicyExtractionService(LlmClient llm) {
        this.llm = llm;
        this.mapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public ExtractedPolicy extract(Map<String, String> sections, String fullText) {
        String prompt = buildPrompt(sections, fullText);
        String response = llm.completeJson(SYSTEM_PROMPT, prompt);
        String json = stripFences(response);
        try {
            return mapper.readValue(json, ExtractedPolicy.class);
        } catch (Exception e) {
            log.warn("LLM returned non-conforming JSON, returning empty extraction. response={}", abbreviate(response, 500));
            return new ExtractedPolicy(null, null, null, null, null, "INR", null, null, java.util.List.of(), java.util.List.of());
        }
    }

    public String summarizePlainLanguage(String fullText, String language) {
        String lang = (language == null || language.isBlank()) ? "English" : language;
        String system = "You are an insurance advisor who explains policies in simple " + lang +
                ". Be concrete, neutral, and brief. Avoid jargon. Use 4-6 short bullet points.";
        String user = "Summarize this insurance policy. Focus on:\n" +
                "1. What it covers\n" +
                "2. What it does NOT cover (the most important exclusions)\n" +
                "3. Premium and coverage amount\n" +
                "4. Waiting periods and sub-limits\n\n" +
                "Policy text:\n" + abbreviate(fullText, 12000);
        return llm.complete(system, user);
    }

    private String buildPrompt(Map<String, String> sections, String fullText) {
        StringBuilder sb = new StringBuilder();
        sb.append("Extract structured fields from this insurance policy.\n\n");
        if (sections != null && !sections.isEmpty()) {
            sb.append("Detected sections:\n");
            sections.forEach((k, v) -> sb.append("== ").append(k).append(" ==\n").append(abbreviate(v, 2500)).append("\n\n"));
        }
        sb.append("Full text (truncated):\n").append(abbreviate(fullText, 8000));
        return sb.toString();
    }

    private String stripFences(String s) {
        if (s == null) return "{}";
        Matcher m = JSON_FENCE.matcher(s);
        if (m.find()) return m.group(1).trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) return s.substring(start, end + 1);
        return s.trim();
    }

    private String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "\n...[truncated]";
    }

    private static final String SYSTEM_PROMPT = """
            You are an expert at extracting structured data from Indian insurance policy documents
            (health, term life, motor, travel, home). Return a single JSON object with this schema:
            {
              "insurer": string|null,
              "productName": string|null,
              "policyType": "HEALTH"|"TERM_LIFE"|"MOTOR"|"TRAVEL"|"HOME"|"OTHER"|null,
              "coverageAmount": number|null,
              "annualPremium": number|null,
              "currency": "INR"|"USD"|...,
              "claimRatio": number|null,        // e.g. 0.957 for 95.7%
              "waitingPeriodDays": integer|null,
              "exclusions": string[],
              "subLimits": [{"category": string, "amount": number|null, "note": string|null}]
            }
            Rules:
            - Use null when the field is absent or unclear. Do NOT invent values.
            - Convert lakhs/crores to base units (1 lakh = 100000, 1 crore = 10000000).
            - claimRatio must be a fraction in [0,1].
            - exclusions: short clauses, max 12 items, deduplicated.
            - Return ONLY the JSON object, no commentary, no markdown fences.
            """;
}
