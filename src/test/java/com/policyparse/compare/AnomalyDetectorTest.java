package com.policyparse.compare;

import com.policyparse.domain.Policy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnomalyDetectorTest {

    private final AnomalyDetector detector = new AnomalyDetector();

    @Test
    void commonExclusionsDoNotFlag() {
        Policy p = new Policy();
        p.setExclusions(List.of("Pre-existing diseases", "War", "Self-inflicted injuries", "Cosmetic surgery"));

        List<String> anomalies = detector.detect(p);

        assertThat(anomalies).isEmpty();
    }

    @Test
    void unusualExclusionsAreFlagged() {
        Policy p = new Policy();
        p.setExclusions(List.of("Mental illness coverage excluded", "Maternity related expenses"));

        List<String> anomalies = detector.detect(p);

        assertThat(anomalies).hasSize(2)
                .anyMatch(a -> a.contains("Mental"))
                .anyMatch(a -> a.contains("Maternity"));
    }

    @Test
    void longWaitingPeriodFlags() {
        Policy p = new Policy();
        p.setWaitingPeriodDays(900);

        List<String> anomalies = detector.detect(p);

        assertThat(anomalies).anyMatch(a -> a.contains("waiting period"));
    }

    @Test
    void lowClaimRatioFlags() {
        Policy p = new Policy();
        p.setClaimRatio(new BigDecimal("0.72"));

        List<String> anomalies = detector.detect(p);

        assertThat(anomalies).anyMatch(a -> a.contains("claim settlement ratio"));
    }
}
