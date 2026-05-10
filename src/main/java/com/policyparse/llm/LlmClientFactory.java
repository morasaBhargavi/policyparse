package com.policyparse.llm;

import com.policyparse.config.PolicyParseProperties;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
public class LlmClientFactory {

    private static final Logger log = LoggerFactory.getLogger(LlmClientFactory.class);

    @Bean
    public LlmClient llmClient(PolicyParseProperties props) {
        PolicyParseProperties.Llm cfg = props.getLlm();
        String provider = cfg.getProvider() == null ? "openai" : cfg.getProvider().toLowerCase();

        ChatLanguageModel model;
        if ("anthropic".equals(provider) && cfg.getAnthropicApiKey() != null && !cfg.getAnthropicApiKey().isBlank()) {
            log.info("LLM provider: anthropic, model={}", cfg.getAnthropicModel());
            model = AnthropicChatModel.builder()
                    .apiKey(cfg.getAnthropicApiKey())
                    .modelName(cfg.getAnthropicModel())
                    .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
                    .build();
        } else if ("openai".equals(provider) && cfg.getOpenaiApiKey() != null && !cfg.getOpenaiApiKey().isBlank()) {
            log.info("LLM provider: openai, model={}", cfg.getOpenaiModel());
            model = OpenAiChatModel.builder()
                    .apiKey(cfg.getOpenaiApiKey())
                    .modelName(cfg.getOpenaiModel())
                    .responseFormat("json_object")
                    .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
                    .build();
        } else {
            log.warn("No LLM API key configured — using stub client. Set OPENAI_API_KEY or ANTHROPIC_API_KEY to enable extraction.");
            return new StubLlmClient();
        }

        ChatLanguageModel finalModel = model;
        return new LlmClient() {
            @Override
            public String completeJson(String systemPrompt, String userPrompt) {
                return finalModel.generate(List.of(
                        SystemMessage.from(systemPrompt + "\n\nReturn ONLY valid JSON. No prose, no markdown fences."),
                        UserMessage.from(userPrompt)
                )).content().text();
            }

            @Override
            public String complete(String systemPrompt, String userPrompt) {
                return finalModel.generate(List.of(
                        SystemMessage.from(systemPrompt),
                        UserMessage.from(userPrompt)
                )).content().text();
            }
        };
    }
}
