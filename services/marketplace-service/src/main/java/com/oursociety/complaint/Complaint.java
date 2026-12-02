package com.oursociety.complaint;

import com.oursociety.order.FoodOrder;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** A locally owned complaint; status history is stored separately so each administrative response is retained. */
@Entity
@Table(name = "societycrave_complaints", indexes = {
    @Index(name = "idx_sc_complaint_creator", columnList = "created_by_user_id,created_at"),
    @Index(name = "idx_sc_complaint_status", columnList = "status,created_at")
}, uniqueConstraints = @UniqueConstraint(name = "uk_sc_complaint_reference", columnNames = "reference"))
public class Complaint {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @Column(nullable = false, length = 32) private String reference;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "order_id") private FoodOrder order;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Category category;
    @Column(nullable = false, length = 4000) private String description;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status = Status.OPEN;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();

    protected Complaint() {}
    public Complaint(UUID creator, FoodOrder order, Category category, String description) {
        this.reference = "SC-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        this.createdByUserId = creator;
        this.order = order;
        this.category = category;
        this.description = description;
    }
    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public FoodOrder getOrder() { return order; }
    public Category getCategory() { return category; }
    public String getDescription() { return description; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void update(Status status) { this.status = status; this.updatedAt = Instant.now(); }

    public enum Category { ORDER, PAYMENT, FOOD_QUALITY, CHEF_BEHAVIOR, APP_ISSUE, OTHER }
    public enum Status { OPEN, IN_PROGRESS, RESOLVED, CLOSED }
}
