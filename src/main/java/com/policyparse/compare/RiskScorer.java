package com.policyparse.compare;

import com.policyparse.domain.Policy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Translates a policy's structured fields into a 0-100 risk score and a "grade" letter.
 * Lower is better (less buyer risk). Rules are heuristic and tuned for Indian health
 * insurance, the dominant policy type uploaded.
 *
 * Components (weighted):
 *  - claim settlement ratio   (40 pts) : industry good >= 95%, weak <= 80%
 *  - waiting period           (20 pts) : 0-90d ideal, > 730d unusually long
 *  - exclusion count          (15 pts) : > 15 flagged exclusions adds risk
 *  - flagged anomalies        (15 pts) : 5 pts each, capped
 *  - premium density          (10 pts) : premium-per-lakh > 1500 is expensive
 */
@Component
public class RiskScorer {

    public Result score(Policy p) {
        double risk = 0;
        StringBuilder why = new StringBuilder();

        if (p.getClaimRatio() != null) {
            double cr = p.getClaimRatio().doubleValue();
            double pts = clamp(40 * (1 - (cr - 0.80) / 0.15), 0, 40);
            risk += pts;
            if (pts > 5) why.append(String.format("claim ratio %.1f%% (+%.0f); ", cr * 100, pts));
        } else {
            risk += 20; why.append("claim ratio unknown (+20); ");
        }

        if (p.getWaitingPeriodDays() != null) {
            int wp = p.getWaitingPeriodDays();
            double pts = clamp((wp - 90) / 30.0, 0, 20);
            risk += pts;
            if (pts > 1) why.append(String.format("waiting %dd (+%.0f); ", wp, pts));
        }

        int exCount = p.getExclusions() == null ? 0 : p.getExclusions().size();
        if (exCount > 8) {
            double pts = Math.min(15, (exCount - 8) * 1.5);
            risk += pts;
            why.append(String.format("%d exclusions (+%.0f); ", exCount, pts));
        }

        int anomalies = p.getAnomalies() == null ? 0 : p.getAnomalies().size();
        if (anomalies > 0) {
            double pts = Math.min(15, anomalies * 5);
            risk += pts;
            why.append(String.format("%d anomalies (+%.0f); ", anomalies, pts));
        }

        if (p.getAnnualPremium() != null && p.getCoverageAmount() != null
                && p.getCoverageAmount().signum() > 0) {
            double perLakh = p.getAnnualPremium()
                    .multiply(BigDecimal.valueOf(100000))
                    .doubleValue() / p.getCoverageAmount().doubleValue();
            double pts = clamp((perLakh - 800) / 80.0, 0, 10);
            risk += pts;
            if (pts > 1) why.append(String.format("expensive (Rs.%.0f/lakh, +%.0f); ", perLakh, pts));
        }

        int rounded = (int) Math.round(clamp(risk, 0, 100));
        return new Result(rounded, grade(rounded), why.toString().trim());
    }

    private String grade(int score) {
        if (score <= 20) return "A";
        if (score <= 40) return "B";
        if (score <= 60) return "C";
        if (score <= 80) return "D";
        return "E";
    }

    private double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public record Result(int score, String grade, String rationale) {}
}
