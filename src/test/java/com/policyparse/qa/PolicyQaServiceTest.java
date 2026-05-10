package com.policyparse.qa;

import com.policyparse.domain.Policy;
import com.policyparse.llm.LlmClient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyQaServiceTest {

    @Test
    void retrievesRelevantChunkAndCallsLlm() {
        AtomicReference<String> capturedUserPrompt = new AtomicReference<>();
        LlmClient stub = new LlmClient() {
            @Override public String completeJson(String s, String u) { return "{}"; }
            @Override public String complete(String s, String u) {
                capturedUserPrompt.set(u);
                return "Maternity is covered after 36 months. [#0]";
            }
        };
        var qa = new PolicyQaService(stub);

        Policy p = new Policy();
        p.setRawText("""
                This policy covers hospitalisation up to Rs. 10 lakhs.
                Pre-existing diseases are covered after 36 months.
                Maternity benefit is available after a waiting period of 36 months.
                Cosmetic surgery is excluded permanently.
                """);

        Map<String, Object> result = qa.ask(p, "Is maternity covered, and after how long?");

        assertThat(result).containsKey("answer");
        assertThat((String) result.get("answer")).contains("Maternity");
        assertThat((List<?>) result.get("citations")).isNotEmpty();
        assertThat(capturedUserPrompt.get()).contains("Maternity");
    }

    @Test
    void returnsErrorWhenTextNotExtracted() {
        var qa = new PolicyQaService(new LlmClient() {
            @Override public String completeJson(String s, String u) { return "{}"; }
            @Override public String complete(String s, String u) { return "x"; }
        });
        Policy p = new Policy();
        Map<String, Object> result = qa.ask(p, "anything?");
        assertThat(result).containsKey("error");
    }

    @Test
    void blankQuestionRejected() {
        var qa = new PolicyQaService(new LlmClient() {
            @Override public String completeJson(String s, String u) { return "{}"; }
            @Override public String complete(String s, String u) { return "x"; }
        });
        Policy p = new Policy();
        p.setRawText("some text");
        assertThat(qa.ask(p, "")).containsKey("error");
        assertThat(qa.ask(p, null)).containsKey("error");
    }
}
