package com.policyparse.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "policies", indexes = {
        @Index(name = "idx_policies_owner", columnList = "owner_id"),
        @Index(name = "idx_policies_insurer", columnList = "insurer")
})
public class Policy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false)
    private String originalFilename;

    @Column(nullable = false)
    private String storedPath;

    private String insurer;
    private String productName;
    private String policyType;

    @Column(precision = 18, scale = 2)
    private BigDecimal coverageAmount;

    @Column(precision = 18, scale = 2)
    private BigDecimal annualPremium;

    private String currency;

    @Column(precision = 6, scale = 3)
    private BigDecimal claimRatio;

    private Integer waitingPeriodDays;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String rawText;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "policy_summaries", joinColumns = @JoinColumn(name = "policy_id"))
    @MapKeyColumn(name = "language", length = 32)
    @Column(name = "summary", columnDefinition = "TEXT")
    private Map<String, String> plainSummaries = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExtractionStatus extractionStatus;

    @Column(columnDefinition = "TEXT")
    private String extractionError;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "policy_exclusions", joinColumns = @JoinColumn(name = "policy_id"))
    @Column(name = "exclusion", columnDefinition = "TEXT")
    private List<String> exclusions = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "policy_sublimits", joinColumns = @JoinColumn(name = "policy_id"))
    private List<SubLimit> subLimits = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "policy_anomalies", joinColumns = @JoinColumn(name = "policy_id"))
    @Column(name = "anomaly", columnDefinition = "TEXT")
    private List<String> anomalies = new ArrayList<>();

    @Column(nullable = false)
    private Instant createdAt;

    private Instant updatedAt;

    public Policy() {}

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        updatedAt = createdAt;
        if (extractionStatus == null) extractionStatus = ExtractionStatus.PENDING;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public static Builder builder() { return new Builder(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String v) { this.originalFilename = v; }
    public String getStoredPath() { return storedPath; }
    public void setStoredPath(String v) { this.storedPath = v; }
    public String getInsurer() { return insurer; }
    public void setInsurer(String v) { this.insurer = v; }
    public String getProductName() { return productName; }
    public void setProductName(String v) { this.productName = v; }
    public String getPolicyType() { return policyType; }
    public void setPolicyType(String v) { this.policyType = v; }
    public BigDecimal getCoverageAmount() { return coverageAmount; }
    public void setCoverageAmount(BigDecimal v) { this.coverageAmount = v; }
    public BigDecimal getAnnualPremium() { return annualPremium; }
    public void setAnnualPremium(BigDecimal v) { this.annualPremium = v; }
    public String getCurrency() { return currency; }
    public void setCurrency(String v) { this.currency = v; }
    public BigDecimal getClaimRatio() { return claimRatio; }
    public void setClaimRatio(BigDecimal v) { this.claimRatio = v; }
    public Integer getWaitingPeriodDays() { return waitingPeriodDays; }
    public void setWaitingPeriodDays(Integer v) { this.waitingPeriodDays = v; }
    public String getRawText() { return rawText; }
    public void setRawText(String v) { this.rawText = v; }
    public Map<String, String> getPlainSummaries() { return plainSummaries; }
    public void setPlainSummaries(Map<String, String> v) { this.plainSummaries = v == null ? new HashMap<>() : v; }
    public ExtractionStatus getExtractionStatus() { return extractionStatus; }
    public void setExtractionStatus(ExtractionStatus v) { this.extractionStatus = v; }
    public String getExtractionError() { return extractionError; }
    public void setExtractionError(String v) { this.extractionError = v; }
    public List<String> getExclusions() { return exclusions; }
    public void setExclusions(List<String> v) { this.exclusions = v == null ? new ArrayList<>() : v; }
    public List<SubLimit> getSubLimits() { return subLimits; }
    public void setSubLimits(List<SubLimit> v) { this.subLimits = v == null ? new ArrayList<>() : v; }
    public List<String> getAnomalies() { return anomalies; }
    public void setAnomalies(List<String> v) { this.anomalies = v == null ? new ArrayList<>() : v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public static final class Builder {
        private final Policy p = new Policy();
        public Builder ownerId(Long v) { p.ownerId = v; return this; }
        public Builder originalFilename(String v) { p.originalFilename = v; return this; }
        public Builder storedPath(String v) { p.storedPath = v; return this; }
        public Builder extractionStatus(ExtractionStatus v) { p.extractionStatus = v; return this; }
        public Policy build() { return p; }
    }
}
