package com.policyparse.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.policyparse.config.PolicyParseProperties;
import com.policyparse.domain.Policy;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Thin Elasticsearch client built on java.net.http. Boots fine when ES is unreachable —
 * indexing and search become no-ops and the search endpoint returns an empty result.
 */
@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    private final PolicyParseProperties.Search cfg;
    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();
    private boolean ready;

    public SearchService(PolicyParseProperties props) {
        this.cfg = props.getSearch();
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @PostConstruct
    void init() {
        if (!cfg.isEnabled()) {
            log.info("Elasticsearch disabled — search endpoints will return empty results.");
            return;
        }
        try {
            HttpResponse<String> ping = http.send(
                    HttpRequest.newBuilder(URI.create(cfg.getUri())).timeout(Duration.ofSeconds(3)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (ping.statusCode() / 100 == 2) {
                ensureIndex();
                ready = true;
                log.info("Elasticsearch ready at {}", cfg.getUri());
            } else {
                log.warn("Elasticsearch ping returned {}", ping.statusCode());
            }
        } catch (Exception e) {
            log.warn("Elasticsearch unreachable ({}) — search disabled", e.getMessage());
        }
    }

    private void ensureIndex() throws Exception {
        URI idx = URI.create(cfg.getUri() + "/" + cfg.getIndex());
        HttpResponse<String> head = http.send(
                HttpRequest.newBuilder(idx).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        if (head.statusCode() == 200) return;

        String body = """
                {
                  "mappings": {
                    "properties": {
                      "ownerId":         {"type": "keyword"},
                      "insurer":         {"type": "keyword"},
                      "productName":     {"type": "text"},
                      "policyType":      {"type": "keyword"},
                      "rawText":         {"type": "text"},
                      "exclusions":      {"type": "text"},
                      "coverageAmount":  {"type": "double"},
                      "annualPremium":   {"type": "double"},
                      "createdAt":       {"type": "date"}
                    }
                  }
                }
                """;
        HttpResponse<String> create = http.send(
                HttpRequest.newBuilder(idx)
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (create.statusCode() / 100 != 2) {
            log.warn("ES create index returned {}: {}", create.statusCode(), create.body());
        }
    }

    public void index(Policy policy) {
        if (!ready) return;
        try {
            ObjectNode doc = mapper.createObjectNode();
            doc.put("ownerId", String.valueOf(policy.getOwnerId()));
            doc.put("insurer", policy.getInsurer());
            doc.put("productName", policy.getProductName());
            doc.put("policyType", policy.getPolicyType());
            doc.put("rawText", policy.getRawText());
            ArrayNode exs = doc.putArray("exclusions");
            if (policy.getExclusions() != null) policy.getExclusions().forEach(exs::add);
            if (policy.getCoverageAmount() != null) doc.put("coverageAmount", policy.getCoverageAmount());
            if (policy.getAnnualPremium() != null) doc.put("annualPremium", policy.getAnnualPremium());
            if (policy.getCreatedAt() != null) doc.put("createdAt", policy.getCreatedAt().toString());

            URI url = URI.create(cfg.getUri() + "/" + cfg.getIndex() + "/_doc/" + policy.getId());
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(url)
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(doc)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) {
                log.warn("ES index returned {}: {}", r.statusCode(), r.body());
            }
        } catch (Exception e) {
            log.warn("ES index failed: {}", e.getMessage());
        }
    }

    public List<SearchHit> search(Long ownerId, String query) {
        if (!ready || query == null || query.isBlank()) return List.of();
        try {
            ObjectNode root = mapper.createObjectNode();
            ObjectNode bool = root.putObject("query").putObject("bool");
            ArrayNode must = bool.putArray("must");
            ObjectNode multi = must.addObject().putObject("multi_match");
            multi.put("query", query);
            ArrayNode fields = multi.putArray("fields");
            fields.add("rawText"); fields.add("exclusions"); fields.add("productName"); fields.add("insurer");
            ArrayNode filter = bool.putArray("filter");
            filter.addObject().putObject("term").put("ownerId", String.valueOf(ownerId));
            root.put("size", 25);
            ObjectNode highlight = root.putObject("highlight");
            highlight.putObject("fields").putObject("rawText").put("fragment_size", 160).put("number_of_fragments", 2);

            URI url = URI.create(cfg.getUri() + "/" + cfg.getIndex() + "/_search");
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(url)
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(root)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());

            if (r.statusCode() / 100 != 2) {
                log.warn("ES search returned {}", r.statusCode());
                return List.of();
            }
            JsonNode hits = mapper.readTree(r.body()).path("hits").path("hits");
            List<SearchHit> out = new ArrayList<>();
            for (JsonNode h : hits) {
                Long id = Long.parseLong(h.path("_id").asText());
                double score = h.path("_score").asDouble();
                String snippet = h.path("highlight").path("rawText").isArray() && h.path("highlight").path("rawText").size() > 0
                        ? h.path("highlight").path("rawText").get(0).asText() : null;
                out.add(new SearchHit(id, score, snippet));
            }
            return out;
        } catch (Exception e) {
            log.warn("ES search failed: {}", e.getMessage());
            return List.of();
        }
    }

    public boolean isReady() { return ready; }

    public record SearchHit(Long policyId, double score, String snippet) {}
}
