package com.policyparse.policy;

import com.policyparse.compare.RiskScorer;
import com.policyparse.domain.ExtractionStatus;
import com.policyparse.domain.Policy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class PolicyDtos {
    private PolicyDtos() {}

    public record PolicySummary(
            Long id,
            String originalFilename,
            String insurer,
            String productName,
            String policyType,
            BigDecimal coverageAmount,
            BigDecimal annualPremium,
            String currency,
            BigDecimal claimRatio,
            Integer waitingPeriodDays,
            ExtractionStatus extractionStatus,
            String extractionError,
            Instant createdAt
    ) {
        public static PolicySummary from(Policy p) {
            return new PolicySummary(
                    p.getId(), p.getOriginalFilename(), p.getInsurer(), p.getProductName(),
                    p.getPolicyType(), p.getCoverageAmount(), p.getAnnualPremium(),
                    p.getCurrency(), p.getClaimRatio(), p.getWaitingPeriodDays(),
                    p.getExtractionStatus(), p.getExtractionError(), p.getCreatedAt());
        }
    }

    public record PolicyDetail(
            PolicySummary summary,
            List<String> exclusions,
            List<SubLimitDto> subLimits,
            List<String> anomalies,
            Map<String, String> plainSummaries,
            RiskInfo risk
    ) {
        public static PolicyDetail from(Policy p, RiskScorer.Result risk) {
            RiskInfo info = risk == null ? null : new RiskInfo(risk.score(), risk.grade(), risk.rationale());
            return new PolicyDetail(
                    PolicySummary.from(p),
                    p.getExclusions(),
                    p.getSubLimits().stream().map(SubLimitDto::from).toList(),
                    p.getAnomalies(),
                    p.getPlainSummaries(),
                    info);
        }
    }

    public record SubLimitDto(String category, BigDecimal amount, String note) {
        public static SubLimitDto from(com.policyparse.domain.SubLimit s) {
            return new SubLimitDto(s.getCategory(), s.getAmount(), s.getNote());
        }
    }

    public record RiskInfo(int score, String grade, String rationale) {}

    public record LeaderboardRow(
            Long policyId,
            String insurer,
            String productName,
            BigDecimal coverageAmount,
            BigDecimal annualPremium,
            BigDecimal premiumPerLakh,
            BigDecimal claimRatio,
            int riskScore,
            String riskGrade
    ) {}
}
