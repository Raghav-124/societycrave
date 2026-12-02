package com.oursociety.ai;

import com.oursociety.admin.AdminActionAudit;
import com.oursociety.admin.AdminActionAuditRepository;
import com.oursociety.security.CurrentUserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Admin-only complaint assistance. The existing /api/admin security matcher authorizes each request. */
@RestController
@RequestMapping("/api/admin/marketplace/complaints")
public class AiAdminController {
    private final AiService ai;
    private final CurrentUserService currentUser;
    private final AdminActionAuditRepository audit;

    public AiAdminController(AiService ai, CurrentUserService currentUser, AdminActionAuditRepository audit) {
        this.ai = ai;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @PostMapping("/{complaintId}/ai-summary")
    AiContracts.ComplaintSummary summarize(Authentication authentication, @PathVariable UUID complaintId) {
        UUID actor = currentUser.requireUserId(authentication);
        AiContracts.ComplaintSummary result = ai.summarizeComplaint(actor, complaintId);
        audit.save(new AdminActionAudit(actor, "COMPLAINT_AI_SUMMARY_VIEWED", "COMPLAINT",
            complaintId.toString(), "source=" + result.source() + "; human review required"));
        return result;
    }
}
