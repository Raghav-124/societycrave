package com.oursociety.adminaccount;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Identity-owned password account; customer OAuth users remain in the separate user table. */
@Entity
@Table(name = "societycrave_admin_accounts")
public class AdminAccount {
    @Id
    private UUID id;

    @Column(name = "username_normalized", nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "admin_role", nullable = false, length = 32)
    private AdminRole role;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "credential_version", nullable = false)
    private int credentialVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_successful_login_at")
    private Instant lastSuccessfulLoginAt;

    protected AdminAccount() {}

    public AdminAccount(String username, String passwordHash, AdminRole role, boolean mustChangePassword) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.mustChangePassword = mustChangePassword;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void recordSuccessfulLogin() { lastSuccessfulLoginAt = Instant.now(); updatedAt = lastSuccessfulLoginAt; }
    public void changePassword(String hash, boolean requireChange) {
        passwordHash = hash;
        mustChangePassword = requireChange;
        credentialVersion++;
        updatedAt = Instant.now();
    }
    public void setActive(boolean value) { active = value; credentialVersion++; updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public AdminRole getRole() { return role; }
    public boolean isActive() { return active; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public int getCredentialVersion() { return credentialVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getLastSuccessfulLoginAt() { return lastSuccessfulLoginAt; }

    public enum AdminRole { ADMIN, MARKETPLACE_ADMIN }
}
