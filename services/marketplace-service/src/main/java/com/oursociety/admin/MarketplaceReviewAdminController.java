package com.oursociety.admin;

import com.oursociety.interaction.MarketplaceInteractionService;
import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/** Moderates review visibility with a same-transaction actor audit record. */
@RestController
@RequestMapping("/api/admin/marketplace/reviews")
public class MarketplaceReviewAdminController {
    private final MarketplaceInteractionService interactions;
    private final CurrentUserService users;
    private final AdminActionAuditRepository audit;
    public MarketplaceReviewAdminController(MarketplaceInteractionService interactions,CurrentUserService users,AdminActionAuditRepository audit){
        this.interactions=interactions;this.users=users;this.audit=audit;
    }
    @GetMapping
    Object reviews(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size,
                   @RequestParam(required=false) String status){return interactions.reviewsForAdmin(status,page,size);}
    @PatchMapping("/{id}")
    @Transactional
    void moderate(Authentication auth,@PathVariable UUID id,@Valid @RequestBody ModerationRequest request){
        interactions.moderateReview(id,request.visible());
        audit.save(new AdminActionAudit(users.requireUserId(auth),"REVIEW_MODERATED","REVIEW",id.toString(),
            "visible="+request.visible()+"; at="+Instant.now()));
    }
    public record ModerationRequest(@NotNull Boolean visible){}
}
