package com.oursociety.adminaccount;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface AdminSessionRepository extends JpaRepository<AdminSession, UUID> {
    boolean existsByIdAndAccountIdAndCredentialVersionAndExpiresAtAfterAndRevokedAtIsNull(
        UUID id, UUID accountId, int credentialVersion, Instant now);
    @Modifying
    @Query("delete from AdminSession session where session.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
