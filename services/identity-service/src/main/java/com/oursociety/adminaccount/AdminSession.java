package com.oursociety.adminaccount;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Persistent jti record permits immediate single-session logout across both backend services. */
@Entity
@Table(name = "societycrave_admin_sessions")
public class AdminSession {
    @Id @Column(name = "session_id") private UUID id;
    @Column(name = "admin_account_id", nullable = false) private UUID accountId;
    @Column(name = "credential_version", nullable = false) private int credentialVersion;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "revoked_at") private Instant revokedAt;

    protected AdminSession() {}
    public AdminSession(UUID id, AdminAccount account, Instant expiresAt) {
        this.id = id;
        this.accountId = account.getId();
        this.credentialVersion = account.getCredentialVersion();
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }
    public void revoke() { if (revokedAt == null) revokedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getAccountId() { return accountId; }
    public int getCredentialVersion() { return credentialVersion; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
}
