package com.policyparse.policy;

import com.policyparse.compare.AnomalyDetector;
import com.policyparse.compare.RiskScorer;
import com.policyparse.domain.ExtractionStatus;
import com.policyparse.domain.Policy;
import com.policyparse.domain.SubLimit;
import com.policyparse.llm.ExtractedPolicy;
import com.policyparse.llm.PolicyExtractionService;
import com.policyparse.pdf.PdfTextExtractor;
import com.policyparse.pdf.SectionSplitter;
import com.policyparse.repo.PolicyRepository;
import com.policyparse.search.SearchService;
import com.policyparse.storage.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PolicyService {

    private static final Logger log = LoggerFactory.getLogger(PolicyService.class);

    private final PolicyRepository policies;
    private final FileStorageService storage;
    private final PdfTextExtractor pdfExtractor;
    private final SectionSplitter splitter;
    private final PolicyExtractionService llmExtraction;
    private final AnomalyDetector anomalyDetector;
    private final RiskScorer riskScorer;
    private final SearchService search;

    public PolicyService(PolicyRepository policies,
                         FileStorageService storage,
                         PdfTextExtractor pdfExtractor,
                         SectionSplitter splitter,
                         PolicyExtractionService llmExtraction,
                         AnomalyDetector anomalyDetector,
                         RiskScorer riskScorer,
                         SearchService search) {
        this.policies = policies;
        this.storage = storage;
        this.pdfExtractor = pdfExtractor;
        this.splitter = splitter;
        this.llmExtraction = llmExtraction;
        this.anomalyDetector = anomalyDetector;
        this.riskScorer = riskScorer;
        this.search = search;
    }

    public RiskScorer.Result risk(Policy p) {
        return riskScorer.score(p);
    }

    @Transactional
    public Policy uploadAndQueue(Long ownerId, MultipartFile file) throws IOException {
        Path path = storage.store(ownerId, file);
        if (!pdfExtractor.isPdf(path)) {
            throw new IllegalArgumentException("uploaded file is not a PDF");
        }
        Policy p = Policy.builder()
                .ownerId(ownerId)
                .originalFilename(file.getOriginalFilename())
                .storedPath(path.toString())
                .extractionStatus(ExtractionStatus.PENDING)
                .build();
        return policies.save(p);
    }

    @Async
    public void runExtractionAsync(Long policyId) {
        try {
            runExtraction(policyId);
        } catch (Exception e) {
            log.error("extraction failed for policy {}", policyId, e);
        }
    }

    @Transactional
    public void runExtraction(Long policyId) {
        Policy p = policies.findById(policyId).orElseThrow();
        p.setExtractionStatus(ExtractionStatus.EXTRACTING);
        policies.save(p);

        try {
            String rawText = pdfExtractor.extract(Path.of(p.getStoredPath()));
            Map<String, String> sections = splitter.split(rawText);
            ExtractedPolicy extracted = llmExtraction.extract(sections, rawText);

            p.setRawText(rawText);
            p.setInsurer(extracted.insurer());
            p.setProductName(extracted.productName());
            p.setPolicyType(extracted.policyType());
            p.setCoverageAmount(extracted.coverageAmount());
            p.setAnnualPremium(extracted.annualPremium());
            p.setCurrency(extracted.currency() == null ? "INR" : extracted.currency());
            p.setClaimRatio(extracted.claimRatio());
            p.setWaitingPeriodDays(extracted.waitingPeriodDays());
            p.setExclusions(extracted.exclusions() == null ? new ArrayList<>() : new ArrayList<>(extracted.exclusions()));
            List<SubLimit> sublimits = new ArrayList<>();
            if (extracted.subLimits() != null) {
                extracted.subLimits().forEach(sl -> sublimits.add(
                        SubLimit.builder().category(sl.category()).amount(sl.amount()).note(sl.note()).build()));
            }
            p.setSubLimits(sublimits);
            p.setAnomalies(anomalyDetector.detect(p));
            p.setExtractionStatus(ExtractionStatus.COMPLETED);
            p.setExtractionError(null);

            policies.save(p);
            search.index(p);
        } catch (Exception e) {
            log.error("extraction failed for policy {}", policyId, e);
            p.setExtractionStatus(ExtractionStatus.FAILED);
            p.setExtractionError(e.getMessage());
            policies.save(p);
        }
    }

    @Transactional(readOnly = true)
    public List<Policy> listForOwner(Long ownerId) {
        return policies.findByOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    @Transactional(readOnly = true)
    public Policy getOwned(Long ownerId, Long id) {
        Policy p = policies.findById(id).orElseThrow();
        if (!p.getOwnerId().equals(ownerId)) {
            throw new SecurityException("not owner");
        }
        return p;
    }

    @Transactional
    public String summarize(Long ownerId, Long id, String language) {
        Policy p = getOwned(ownerId, id);
        if (p.getRawText() == null || p.getRawText().isBlank()) {
            return "Policy text not yet extracted.";
        }
        String key = normalizeLang(language);
        String cached = p.getPlainSummaries().get(key);
        if (cached != null) return cached;

        String summary = llmExtraction.summarizePlainLanguage(p.getRawText(), key);
        p.getPlainSummaries().put(key, summary);
        policies.save(p);
        return summary;
    }

    private String normalizeLang(String language) {
        if (language == null || language.isBlank()) return "English";
        String s = language.trim();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }
}
