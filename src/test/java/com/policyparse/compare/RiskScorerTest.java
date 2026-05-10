package com.policyparse.compare;

import com.policyparse.domain.Policy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RiskScorerTest {

    private final RiskScorer scorer = new RiskScorer();

    @Test
    void greatPolicyScoresLow() {
        Policy p = new Policy();
        p.setClaimRatio(new BigDecimal("0.97"));
        p.setWaitingPeriodDays(30);
        p.setExclusions(List.of("war", "self-inflicted"));
        p.setAnomalies(List.of());
        p.setAnnualPremium(new BigDecimal("8000"));
        p.setCoverageAmount(new BigDecimal("1000000"));

        RiskScorer.Result r = scorer.score(p);

        assertThat(r.score()).isLessThan(20);
        assertThat(r.grade()).isEqualTo("A");
    }

    @Test
    void poorPolicyScoresHigh() {
        Policy p = new Policy();
        p.setClaimRatio(new BigDecimal("0.65"));
        p.setWaitingPeriodDays(900);
        p.setExclusions(List.of("a","b","c","d","e","f","g","h","i","j","k","l","m"));
        p.setAnomalies(List.of("Unusual exclusion: maternity", "Below-average claim settlement ratio"));
        p.setAnnualPremium(new BigDecimal("25000"));
        p.setCoverageAmount(new BigDecimal("1000000"));

        RiskScorer.Result r = scorer.score(p);

        assertThat(r.score()).isGreaterThan(60);
        assertThat(r.grade()).isIn("C", "D", "E");
        assertThat(r.rationale()).contains("claim ratio");
    }

    @Test
    void unknownClaimRatioPenalizesButDoesntCrash() {
        Policy p = new Policy();
        RiskScorer.Result r = scorer.score(p);
        assertThat(r.score()).isBetween(0, 100);
        assertThat(r.rationale()).contains("claim ratio unknown");
    }
}
