package com.oursociety.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Records a cash cancellation assessment without treating it as collected revenue or enforceable debt. */
@Entity
@Table(name = "societycrave_cash_cancellation_assessments", uniqueConstraints =
        @UniqueConstraint(name = "uk_sc_cash_cancel_assessment_order", columnNames = "order_id"))
public class CashCancellationAssessment {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @OneToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "order_id", nullable = false)
    private FoodOrder order;
    @Column(name = "amount_paise", nullable = false) private long amountPaise;
    @Column(name = "policy_version", nullable = false, length = 32) private String policyVersion;
    @Column(nullable = false, length = 128) private String reason;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private Status status = Status.ASSESSED;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "waived_by_user_id", length = 36) private UUID waivedByUserId;
    @Column(name = "waived_at") private Instant waivedAt;
    @Column(name = "waiver_reason", length = 512) private String waiverReason;

    protected CashCancellationAssessment() {}

    public CashCancellationAssessment(FoodOrder order, long amountPaise, String policyVersion, String reason) {
        this.order = order;
        this.amountPaise = amountPaise;
        this.policyVersion = policyVersion == null ? "legacy" : policyVersion;
        this.reason = reason;
    }

    /** Records an audited administrative waiver; no payment or debt collection is implied. */
    public void waive(UUID adminId, String reason) {
        status = Status.WAIVED;
        waivedByUserId = adminId;
        waivedAt = Instant.now();
        waiverReason = reason;
    }

    public UUID getId() { return id; }
    public FoodOrder getOrder() { return order; }
    public long getAmountPaise() { return amountPaise; }
    public String getPolicyVersion() { return policyVersion; }
    public String getReason() { return reason; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public UUID getWaivedByUserId() { return waivedByUserId; }
    public Instant getWaivedAt() { return waivedAt; }
    public String getWaiverReason() { return waiverReason; }

    public enum Status { ASSESSED, WAIVED }
}
