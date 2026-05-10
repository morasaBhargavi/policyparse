package com.policyparse.compare;

import com.policyparse.domain.Policy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Flags exclusion clauses that look unusual compared to common BFSI norms. Pure heuristics
 * — no LLM call — so it runs cheaply on every policy. Rules are calibrated to Indian health
 * insurance, which is the most common policy type uploaded.
 */
@Component
public class AnomalyDetector {

    private static final Set<String> COMMON_EXCLUSIONS_SUBSTRINGS = Set.of(
            "pre-existing", "war", "nuclear", "self-inflicted", "suicide",
            "cosmetic", "experimental", "alcohol", "drug abuse", "hazardous"
    );

    private static final List<Pattern> SUSPICIOUS = List.of(
            Pattern.compile("(?i)mental\\s+(illness|health|disorder)"),
            Pattern.compile("(?i)maternity"),
            Pattern.compile("(?i)hiv|aids"),
            Pattern.compile("(?i)congenital"),
            Pattern.compile("(?i)dental"),
            Pattern.compile("(?i)domiciliary"),
            Pattern.compile("(?i)ayush|ayurved|homeopath"),
            Pattern.compile("(?i)organ\\s+donor"),
            Pattern.compile("(?i)day\\s*care")
    );

    public List<String> detect(Policy policy) {
        List<String> anomalies = new ArrayList<>();
        if (policy.getExclusions() != null) {
            for (String ex : policy.getExclusions()) {
                String lower = ex.toLowerCase();
                boolean common = COMMON_EXCLUSIONS_SUBSTRINGS.stream().anyMatch(lower::contains);
                if (common) continue;
                for (Pattern p : SUSPICIOUS) {
                    if (p.matcher(ex).find()) {
                        anomalies.add("Unusual exclusion: " + ex);
                        break;
                    }
                }
            }
        }
        if (policy.getWaitingPeriodDays() != null && policy.getWaitingPeriodDays() > 730) {
            anomalies.add("Very long waiting period: " + policy.getWaitingPeriodDays() + " days (industry norm ≤ 2 years).");
        }
        if (policy.getClaimRatio() != null
                && policy.getClaimRatio().doubleValue() < 0.80
                && policy.getClaimRatio().doubleValue() > 0) {
            anomalies.add("Below-average claim settlement ratio: "
                    + String.format("%.1f%%", policy.getClaimRatio().doubleValue() * 100));
        }
        return anomalies;
    }
}
