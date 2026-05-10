package com.policyparse.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "policyparse")
public class PolicyParseProperties {

    private Storage storage = new Storage();
    private Search search = new Search();
    private Jwt jwt = new Jwt();
    private Llm llm = new Llm();

    public Storage getStorage() { return storage; }
    public void setStorage(Storage storage) { this.storage = storage; }
    public Search getSearch() { return search; }
    public void setSearch(Search search) { this.search = search; }
    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }
    public Llm getLlm() { return llm; }
    public void setLlm(Llm llm) { this.llm = llm; }

    public static class Storage {
        private String baseDir = "./storage";
        public String getBaseDir() { return baseDir; }
        public void setBaseDir(String baseDir) { this.baseDir = baseDir; }
    }

    public static class Search {
        private boolean enabled = false;
        private String uri = "http://localhost:9200";
        private String index = "policies";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getUri() { return uri; }
        public void setUri(String uri) { this.uri = uri; }
        public String getIndex() { return index; }
        public void setIndex(String index) { this.index = index; }
    }

    public static class Jwt {
        private String secret;
        private long ttlMinutes = 120;

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public long getTtlMinutes() { return ttlMinutes; }
        public void setTtlMinutes(long ttlMinutes) { this.ttlMinutes = ttlMinutes; }
    }

    public static class Llm {
        private String provider = "openai";
        private String openaiApiKey;
        private String openaiModel = "gpt-4o-mini";
        private String anthropicApiKey;
        private String anthropicModel = "claude-haiku-4-5-20251001";
        private int timeoutSeconds = 60;

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public String getOpenaiApiKey() { return openaiApiKey; }
        public void setOpenaiApiKey(String openaiApiKey) { this.openaiApiKey = openaiApiKey; }
        public String getOpenaiModel() { return openaiModel; }
        public void setOpenaiModel(String openaiModel) { this.openaiModel = openaiModel; }
        public String getAnthropicApiKey() { return anthropicApiKey; }
        public void setAnthropicApiKey(String anthropicApiKey) { this.anthropicApiKey = anthropicApiKey; }
        public String getAnthropicModel() { return anthropicModel; }
        public void setAnthropicModel(String anthropicModel) { this.anthropicModel = anthropicModel; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }
}
