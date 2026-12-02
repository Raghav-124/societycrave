package com.oursociety.admin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "societycrave_identity_admin_audit", indexes =
    @Index(name = "idx_sc_identity_admin_audit_created", columnList = "created_at"))
public class IdentityAdminActionAudit {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;
    @Column(nullable = false, length = 64)
    private String action;
    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;
    @Column(name = "target_id", nullable = false, length = 64)
    private String targetId;
    @Column(nullable = false, length = 1000)
    private String detail;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected IdentityAdminActionAudit() {}

    public IdentityAdminActionAudit(UUID actorUserId, String action, String targetType, String targetId, String detail) {
        this.actorUserId = actorUserId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detail = detail;
    }

    public UUID getId() { return id; }
    public UUID getActorUserId() { return actorUserId; }
    public String getAction() { return action; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
