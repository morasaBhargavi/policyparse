package com.policyparse.compare;

import com.policyparse.domain.Policy;
import com.policyparse.repo.PolicyRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class ComparisonService {

    private final PolicyRepository policies;

    public ComparisonService(PolicyRepository policies) {
        this.policies = policies;
    }

    public ComparisonReport compare(Long ownerId, List<Long> policyIds) {
        if (policyIds == null || policyIds.size() < 2) {
            throw new IllegalArgumentException("compare requires at least 2 policy ids");
        }
        List<Policy> rows = policies.findByIdInAndOwnerId(policyIds, ownerId);
        if (rows.size() != policyIds.size()) {
            throw new IllegalArgumentException("one or more policies not found or not owned by user");
        }

        // Stable order matching request
        Map<Long, Policy> byId = new HashMap<>();
        rows.forEach(p -> byId.put(p.getId(), p));
        List<Policy> ordered = policyIds.stream().map(byId::get).toList();

        Set<String> allExclusions = new TreeSet<>();
        ordered.forEach(p -> { if (p.getExclusions() != null) allExclusions.addAll(p.getExclusions()); });

        List<ComparisonRow> rowsOut = new ArrayList<>();
        for (Policy p : ordered) {
            Set<String> own = p.getExclusions() == null ? Set.of() : new HashSet<>(p.getExclusions());
            Set<String> uniqueExclusions = new TreeSet<>(own);
            for (Policy other : ordered) {
                if (other == p) continue;
                if (other.getExclusions() != null) uniqueExclusions.removeAll(other.getExclusions());
            }
            BigDecimal premiumPerLakh = null;
            if (p.getAnnualPremium() != null && p.getCoverageAmount() != null
                    && p.getCoverageAmount().signum() > 0) {
                premiumPerLakh = p.getAnnualPremium()
                        .multiply(BigDecimal.valueOf(100000))
                        .divide(p.getCoverageAmount(), 2, java.math.RoundingMode.HALF_UP);
            }

            rowsOut.add(new ComparisonRow(
                    p.getId(),
                    p.getInsurer(),
                    p.getProductName(),
                    p.getPolicyType(),
                    p.getCoverageAmount(),
                    p.getAnnualPremium(),
                    p.getCurrency(),
                    p.getClaimRatio(),
                    p.getWaitingPeriodDays(),
                    premiumPerLakh,
                    new ArrayList<>(uniqueExclusions),
                    p.getAnomalies() == null ? List.of() : p.getAnomalies()
            ));
        }

        Long bestValueId = pickBestValue(rowsOut);
        Long lowestPremiumId = pickLowestPremium(rowsOut);
        Long highestCoverageId = pickHighestCoverage(rowsOut);

        return new ComparisonReport(rowsOut, allExclusions.stream().toList(),
                bestValueId, lowestPremiumId, highestCoverageId);
    }

    private Long pickBestValue(List<ComparisonRow> rows) {
        return rows.stream()
                .filter(r -> r.premiumPerLakh() != null)
                .min(Comparator.comparing(ComparisonRow::premiumPerLakh))
                .map(ComparisonRow::policyId)
                .orElse(null);
    }

    private Long pickLowestPremium(List<ComparisonRow> rows) {
        return rows.stream()
                .filter(r -> r.annualPremium() != null)
                .min(Comparator.comparing(ComparisonRow::annualPremium))
                .map(ComparisonRow::policyId)
                .orElse(null);
    }

    private Long pickHighestCoverage(List<ComparisonRow> rows) {
        return rows.stream()
                .filter(r -> r.coverageAmount() != null)
                .max(Comparator.comparing(ComparisonRow::coverageAmount))
                .map(ComparisonRow::policyId)
                .orElse(null);
    }

    public record ComparisonRow(
            Long policyId,
            String insurer,
            String productName,
            String policyType,
            BigDecimal coverageAmount,
            BigDecimal annualPremium,
            String currency,
            BigDecimal claimRatio,
            Integer waitingPeriodDays,
            BigDecimal premiumPerLakh,
            List<String> uniqueExclusions,
            List<String> anomalies
    ) {}

    public record ComparisonReport(
            List<ComparisonRow> rows,
            List<String> unionExclusions,
            Long bestValuePolicyId,
            Long lowestPremiumPolicyId,
            Long highestCoveragePolicyId
    ) {}
}
