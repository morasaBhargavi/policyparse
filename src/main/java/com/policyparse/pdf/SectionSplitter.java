package com.policyparse.pdf;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits raw policy text into named sections using heuristic header regexes
 * common to Indian insurance policy documents (health, term, motor, etc.).
 */
@Component
public class SectionSplitter {

    private static final Pattern HEADER = Pattern.compile(
            "(?im)^\\s*(?:\\d+[\\.)]?\\s+)?(coverage|benefits|sum\\s+insured|exclusions?|" +
                    "what\\s+is\\s+not\\s+covered|premium|claim\\s+settlement\\s+ratio|claim\\s+ratio|" +
                    "waiting\\s+period|sub-?limits?|definitions?|grace\\s+period|" +
                    "renewal|cancellation|policy\\s+schedule|insurer|product\\s+name)" +
                    "\\s*[:\\-]?\\s*$");

    public Map<String, String> split(String rawText) {
        Map<String, String> sections = new LinkedHashMap<>();
        if (rawText == null || rawText.isBlank()) {
            return sections;
        }

        Matcher m = HEADER.matcher(rawText);
        int lastEnd = 0;
        String currentName = "preamble";

        while (m.find()) {
            String body = rawText.substring(lastEnd, m.start()).trim();
            if (!body.isEmpty()) {
                sections.merge(currentName, body, (a, b) -> a + "\n\n" + b);
            }
            currentName = normalize(m.group(1));
            lastEnd = m.end();
        }

        String tail = rawText.substring(lastEnd).trim();
        if (!tail.isEmpty()) {
            sections.merge(currentName, tail, (a, b) -> a + "\n\n" + b);
        }

        return sections;
    }

    private String normalize(String raw) {
        String s = raw.toLowerCase().replaceAll("\\s+", "_").replace("-", "_");
        return switch (s) {
            case "what_is_not_covered" -> "exclusions";
            case "claim_settlement_ratio" -> "claim_ratio";
            case "sum_insured" -> "coverage";
            case "benefits" -> "coverage";
            case "exclusion" -> "exclusions";
            case "sublimits", "sub_limits" -> "sublimits";
            default -> s;
        };
    }
}
