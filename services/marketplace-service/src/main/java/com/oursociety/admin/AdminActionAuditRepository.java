package com.oursociety.admin;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface AdminActionAuditRepository extends JpaRepository<AdminActionAudit,UUID>{List<AdminActionAudit> findTop100ByOrderByCreatedAtDesc();}
