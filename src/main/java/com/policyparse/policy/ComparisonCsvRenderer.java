package com.policyparse.policy;

import com.policyparse.compare.ComparisonService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class ComparisonCsvRenderer {

    public String render(ComparisonService.ComparisonReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("policy_id,insurer,product_name,policy_type,coverage_amount,annual_premium,currency,")
          .append("claim_ratio,waiting_period_days,premium_per_lakh,unique_exclusions,anomalies\n");

        for (ComparisonService.ComparisonRow r : report.rows()) {
            sb.append(r.policyId()).append(',');
            sb.append(csv(r.insurer())).append(',');
            sb.append(csv(r.productName())).append(',');
            sb.append(csv(r.policyType())).append(',');
            sb.append(num(r.coverageAmount())).append(',');
            sb.append(num(r.annualPremium())).append(',');
            sb.append(csv(r.currency())).append(',');
            sb.append(num(r.claimRatio())).append(',');
            sb.append(r.waitingPeriodDays() == null ? "" : r.waitingPeriodDays()).append(',');
            sb.append(num(r.premiumPerLakh())).append(',');
            sb.append(csv(joinList(r.uniqueExclusions()))).append(',');
            sb.append(csv(joinList(r.anomalies()))).append('\n');
        }

        sb.append('\n');
        sb.append("verdicts\n");
        sb.append("best_value_policy_id,").append(blank(report.bestValuePolicyId())).append('\n');
        sb.append("lowest_premium_policy_id,").append(blank(report.lowestPremiumPolicyId())).append('\n');
        sb.append("highest_coverage_policy_id,").append(blank(report.highestCoveragePolicyId())).append('\n');
        return sb.toString();
    }

    private String num(BigDecimal v) { return v == null ? "" : v.toPlainString(); }
    private String blank(Object v) { return v == null ? "" : String.valueOf(v); }
    private String joinList(List<String> v) { return v == null ? "" : String.join("; ", v); }

    private String csv(String s) {
        if (s == null) return "";
        boolean needs = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        String out = s.replace("\"", "\"\"");
        return needs ? "\"" + out + "\"" : out;
    }
}
