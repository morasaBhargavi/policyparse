package com.policyparse.policy;

import com.policyparse.compare.ComparisonPdfRenderer;
import com.policyparse.compare.ComparisonService;
import com.policyparse.domain.Policy;
import com.policyparse.qa.PolicyQaService;
import com.policyparse.search.SearchService;
import com.policyparse.security.AuthenticatedUser;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final PolicyService policies;
    private final ComparisonService comparisons;
    private final ComparisonPdfRenderer pdfRenderer;
    private final ComparisonCsvRenderer csvRenderer;
    private final SearchService search;
    private final PolicyQaService qa;

    public PolicyController(PolicyService policies,
                            ComparisonService comparisons,
                            ComparisonPdfRenderer pdfRenderer,
                            ComparisonCsvRenderer csvRenderer,
                            SearchService search,
                            PolicyQaService qa) {
        this.policies = policies;
        this.comparisons = comparisons;
        this.pdfRenderer = pdfRenderer;
        this.csvRenderer = csvRenderer;
        this.search = search;
        this.qa = qa;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@AuthenticationPrincipal AuthenticatedUser user,
                                    @RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "empty file"));
        }
        Policy p = policies.uploadAndQueue(user.id(), file);
        policies.runExtractionAsync(p.getId());
        return ResponseEntity.accepted().body(Map.of(
                "id", p.getId(),
                "status", p.getExtractionStatus(),
                "message", "extraction queued"));
    }

    @PostMapping(value = "/bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> bulkUpload(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam("files") MultipartFile[] files) throws IOException {
        if (files == null || files.length == 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "no files"));
        }
        List<Map<String, Object>> accepted = new ArrayList<>();
        List<Map<String, Object>> rejected = new ArrayList<>();
        for (MultipartFile f : files) {
            try {
                if (f.isEmpty()) {
                    rejected.add(Map.of("filename", String.valueOf(f.getOriginalFilename()), "error", "empty"));
                    continue;
                }
                Policy p = policies.uploadAndQueue(user.id(), f);
                policies.runExtractionAsync(p.getId());
                accepted.add(Map.of("id", p.getId(), "filename", String.valueOf(f.getOriginalFilename())));
            } catch (Exception e) {
                rejected.add(Map.of("filename", String.valueOf(f.getOriginalFilename()), "error", String.valueOf(e.getMessage())));
            }
        }
        return ResponseEntity.accepted().body(Map.of(
                "accepted", accepted,
                "rejected", rejected,
                "queued", accepted.size()));
    }

    @GetMapping
    public List<PolicyDtos.PolicySummary> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return policies.listForOwner(user.id()).stream().map(PolicyDtos.PolicySummary::from).toList();
    }

    @GetMapping("/{id}")
    public PolicyDtos.PolicyDetail get(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable Long id) {
        Policy p = policies.getOwned(user.id(), id);
        return PolicyDtos.PolicyDetail.from(p, policies.risk(p));
    }

    @PostMapping("/{id}/reextract")
    public ResponseEntity<?> reextract(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable Long id) {
        policies.getOwned(user.id(), id);
        policies.runExtractionAsync(id);
        return ResponseEntity.accepted().body(Map.of("status", "queued"));
    }

    @GetMapping("/{id}/summary")
    public Map<String, String> summary(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable Long id,
                                       @RequestParam(value = "language", required = false) String language) {
        return Map.of(
                "language", language == null ? "English" : language,
                "summary", policies.summarize(user.id(), id, language));
    }

    @PostMapping("/{id}/ask")
    public Map<String, Object> ask(@AuthenticationPrincipal AuthenticatedUser user,
                                   @PathVariable Long id,
                                   @RequestBody AskRequest req) {
        Policy p = policies.getOwned(user.id(), id);
        return qa.ask(p, req.question());
    }

    @GetMapping("/leaderboard")
    public List<PolicyDtos.LeaderboardRow> leaderboard(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @RequestParam(value = "sort", required = false, defaultValue = "value") String sort) {
        List<Policy> all = policies.listForOwner(user.id());
        List<PolicyDtos.LeaderboardRow> rows = new ArrayList<>();
        for (Policy p : all) {
            BigDecimal perLakh = null;
            if (p.getAnnualPremium() != null && p.getCoverageAmount() != null
                    && p.getCoverageAmount().signum() > 0) {
                perLakh = p.getAnnualPremium()
                        .multiply(BigDecimal.valueOf(100000))
                        .divide(p.getCoverageAmount(), 2, RoundingMode.HALF_UP);
            }
            var risk = policies.risk(p);
            rows.add(new PolicyDtos.LeaderboardRow(
                    p.getId(), p.getInsurer(), p.getProductName(),
                    p.getCoverageAmount(), p.getAnnualPremium(), perLakh,
                    p.getClaimRatio(), risk.score(), risk.grade()));
        }
        Comparator<PolicyDtos.LeaderboardRow> cmp = switch (sort.toLowerCase()) {
            case "premium" -> Comparator.comparing(
                    PolicyDtos.LeaderboardRow::annualPremium, Comparator.nullsLast(Comparator.naturalOrder()));
            case "coverage" -> Comparator.comparing(
                    PolicyDtos.LeaderboardRow::coverageAmount, Comparator.nullsLast(Comparator.reverseOrder()));
            case "risk" -> Comparator.comparingInt(PolicyDtos.LeaderboardRow::riskScore);
            default -> Comparator.comparing(
                    PolicyDtos.LeaderboardRow::premiumPerLakh, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        rows.sort(cmp);
        return rows;
    }

    @PostMapping("/compare")
    public ComparisonService.ComparisonReport compare(@AuthenticationPrincipal AuthenticatedUser user,
                                                      @RequestBody CompareRequest req) {
        return comparisons.compare(user.id(), req.policyIds());
    }

    @PostMapping("/compare/pdf")
    public ResponseEntity<byte[]> comparePdf(@AuthenticationPrincipal AuthenticatedUser user,
                                             @RequestBody CompareRequest req) throws IOException {
        ComparisonService.ComparisonReport report = comparisons.compare(user.id(), req.policyIds());
        byte[] pdf = pdfRenderer.render(report);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"comparison.pdf\"")
                .body(pdf);
    }

    @PostMapping(value = "/compare/csv", produces = "text/csv")
    public ResponseEntity<byte[]> compareCsv(@AuthenticationPrincipal AuthenticatedUser user,
                                             @RequestBody CompareRequest req) {
        ComparisonService.ComparisonReport report = comparisons.compare(user.id(), req.policyIds());
        byte[] csv = csvRenderer.render(report).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=utf-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"comparison.csv\"")
                .body(csv);
    }

    @GetMapping("/search")
    public Map<String, Object> search(@AuthenticationPrincipal AuthenticatedUser user,
                                      @RequestParam("q") String query) {
        List<SearchService.SearchHit> hits = search.search(user.id(), query);
        return Map.of(
                "ready", search.isReady(),
                "query", query,
                "hits", hits);
    }

    public record CompareRequest(List<Long> policyIds) {}
    public record AskRequest(String question) {}
}
