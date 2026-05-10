package com.policyparse.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

@Embeddable
public class SubLimit {

    @Column(name = "category")
    private String category;

    @Column(name = "amount", precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    public SubLimit() {}

    public static Builder builder() { return new Builder(); }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public static final class Builder {
        private final SubLimit s = new SubLimit();
        public Builder category(String v) { s.category = v; return this; }
        public Builder amount(BigDecimal v) { s.amount = v; return this; }
        public Builder note(String v) { s.note = v; return this; }
        public SubLimit build() { return s; }
    }
}
