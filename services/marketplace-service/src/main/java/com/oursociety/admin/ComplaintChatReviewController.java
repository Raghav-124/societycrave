package com.oursociety.admin;

import com.oursociety.complaint.ComplaintService;
import com.oursociety.interaction.MarketplaceInteractionService;
import com.oursociety.security.CurrentUserService;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.UUID;

/** Allows case-bound chat inspection only after recording the admin access in the audit log. */
@RestController
@RequestMapping("/api/admin/marketplace/complaints")
public class ComplaintChatReviewController {
    private final ComplaintService complaints;
    private final MarketplaceInteractionService interactions;
    private final CurrentUserService users;
    private final AdminActionAuditRepository audit;

    public ComplaintChatReviewController(ComplaintService complaints, MarketplaceInteractionService interactions,
                                         CurrentUserService users, AdminActionAuditRepository audit) {
        this.complaints = complaints;
        this.interactions = interactions;
        this.users = users;
        this.audit = audit;
    }

    @GetMapping("/{complaintId}/messages")
    @Transactional
    Object inspect(Authentication auth, @PathVariable UUID complaintId,
                   @RequestParam(defaultValue = "0") int page,
                   @RequestParam(defaultValue = "30") int size) {
        ComplaintService.ComplaintDetails complaint = complaints.adminDetail(complaintId);
        if (complaint.orderId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This complaint is not linked to an order conversation");
        }
        var result = interactions.complaintMessages(complaint.orderId(), page, size);
        audit.save(new AdminActionAudit(users.requireUserId(auth), "COMPLAINT_CHAT_INSPECTED", "COMPLAINT",
            complaintId.toString(), "page=" + page + "; inspectedAt=" + Instant.now()));
        return result;
    }
}
