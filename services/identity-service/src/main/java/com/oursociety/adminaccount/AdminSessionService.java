package com.oursociety.adminaccount;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Tracks bounded-lifetime admin JWT IDs for immediate logout and cross-service session revocation. */
@Service
public class AdminSessionService {
    private final AdminSessionRepository sessions;
    public AdminSessionService(AdminSessionRepository sessions) { this.sessions = sessions; }

    @Transactional
    public void register(UUID id, AdminAccount account, Instant expiresAt) {
        sessions.deleteExpired(Instant.now());
        sessions.save(new AdminSession(id, account, expiresAt));
    }

    @Transactional(readOnly = true)
    public boolean active(UUID id, UUID accountId, int version) {
        return sessions.existsByIdAndAccountIdAndCredentialVersionAndExpiresAtAfterAndRevokedAtIsNull(
            id, accountId, version, Instant.now());
    }

    @Transactional
    public void revoke(UUID id) {
        sessions.findById(id).ifPresent(AdminSession::revoke);
    }
}
