package com.oursociety.adminaccount;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Records administrative authentication and account lifecycle outcomes without credential material. */
@Entity
@Table(name = "societycrave_admin_account_audit")
public class AdminAccountAudit {
    @Id private UUID id;
    @Column(name = "actor_admin_id") private UUID actorAdminId;
    @Column(name = "actor_username", length = 64) private String actorUsername;
    @Column(nullable = false, length = 64) private String action;
    @Column(name = "target_username", length = 64) private String targetUsername;
    @Column(nullable = false, length = 24) private String outcome;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected AdminAccountAudit() {}

    public AdminAccountAudit(UUID actorAdminId, String actorUsername, String action, String targetUsername, String outcome) {
        this.id = UUID.randomUUID();
        this.actorAdminId = actorAdminId;
        this.actorUsername = actorUsername;
        this.action = action;
        this.targetUsername = targetUsername;
        this.outcome = outcome;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getActorAdminId() { return actorAdminId; }
    public String getActorUsername() { return actorUsername; }
    public String getAction() { return action; }
    public String getTargetUsername() { return targetUsername; }
    public String getOutcome() { return outcome; }
    public Instant getCreatedAt() { return createdAt; }
}
