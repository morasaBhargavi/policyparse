package com.policyparse.pdf;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SectionSplitterTest {

    private final SectionSplitter splitter = new SectionSplitter();

    @Test
    void splitsByCommonHeaders() {
        String text = """
                Some preamble text about the policy.

                Coverage
                Sum insured up to Rs. 10 lakhs for hospitalisation.

                Exclusions
                Pre-existing diseases for first 36 months.
                War, nuclear, self-inflicted injuries.

                Premium
                Annual premium Rs. 12,500 for the base plan.

                Waiting Period
                30 days initial waiting period.
                """;

        Map<String, String> sections = splitter.split(text);

        assertThat(sections).containsKeys("preamble", "coverage", "exclusions", "premium", "waiting_period");
        assertThat(sections.get("exclusions")).contains("Pre-existing diseases");
        assertThat(sections.get("premium")).contains("12,500");
    }

    @Test
    void aliasNormalisation() {
        String text = """
                What is not covered
                Maternity expenses

                Sum Insured
                Rs. 5 lakhs
                """;

        Map<String, String> sections = splitter.split(text);

        assertThat(sections).containsKeys("exclusions", "coverage");
    }

    @Test
    void emptyTextReturnsEmpty() {
        assertThat(splitter.split("")).isEmpty();
        assertThat(splitter.split(null)).isEmpty();
    }
}
