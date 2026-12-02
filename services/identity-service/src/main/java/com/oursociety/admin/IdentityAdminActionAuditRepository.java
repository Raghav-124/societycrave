package com.oursociety.admin;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IdentityAdminActionAuditRepository extends JpaRepository<IdentityAdminActionAudit, UUID> {
    List<IdentityAdminActionAudit> findTop100ByOrderByCreatedAtDesc();
}
