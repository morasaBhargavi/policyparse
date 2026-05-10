package com.policyparse.policy;

import com.policyparse.compare.ComparisonService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ComparisonCsvRendererTest {

    private final ComparisonCsvRenderer renderer = new ComparisonCsvRenderer();

    @Test
    void rendersHeaderAndRows() {
        var row1 = new ComparisonService.ComparisonRow(
                1L, "Star Health", "Comprehensive Plan", "HEALTH",
                new BigDecimal("1000000"), new BigDecimal("12000"), "INR",
                new BigDecimal("0.95"), 30, new BigDecimal("1200.00"),
                List.of("Maternity, after 4 years"), List.of());
        var row2 = new ComparisonService.ComparisonRow(
                2L, "HDFC Ergo", "Optima Restore", "HEALTH",
                new BigDecimal("1000000"), new BigDecimal("9000"), "INR",
                new BigDecimal("0.93"), 30, new BigDecimal("900.00"),
                List.of(), List.of("Unusual exclusion: dental"));
        var report = new ComparisonService.ComparisonReport(
                List.of(row1, row2),
                List.of("War", "Self-inflicted"),
                2L, 2L, 1L);

        String csv = renderer.render(report);

        assertThat(csv).startsWith("policy_id,insurer,product_name,policy_type,");
        assertThat(csv).contains("1,Star Health,Comprehensive Plan,HEALTH,1000000,12000,INR");
        assertThat(csv).contains("\"Maternity, after 4 years\"");
        assertThat(csv).contains("best_value_policy_id,2");
        assertThat(csv).contains("highest_coverage_policy_id,1");
    }
}
