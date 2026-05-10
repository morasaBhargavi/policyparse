package com.policyparse.llm;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExtractedPolicy(
        String insurer,
        String productName,
        String policyType,
        BigDecimal coverageAmount,
        BigDecimal annualPremium,
        String currency,
        BigDecimal claimRatio,
        Integer waitingPeriodDays,
        List<String> exclusions,
        List<ExtractedSubLimit> subLimits
) {
    public record ExtractedSubLimit(String category, BigDecimal amount, String note) {}
}
