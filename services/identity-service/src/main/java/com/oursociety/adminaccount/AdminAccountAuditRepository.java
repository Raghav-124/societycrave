package com.oursociety.adminaccount;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdminAccountAuditRepository extends JpaRepository<AdminAccountAudit, UUID> {
    List<AdminAccountAudit> findTop200ByOrderByCreatedAtDesc();
}
