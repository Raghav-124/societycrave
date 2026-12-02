package com.oursociety.internal;

import com.oursociety.membership.MembershipService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Minimal authenticated membership assertion endpoint consumed by Marketplace only. */
@RestController
@RequestMapping("/api/internal/v1/memberships")
public class InternalMembershipController {
    private final MembershipService memberships;

    public InternalMembershipController(MembershipService memberships) {
        this.memberships = memberships;
    }

    @GetMapping("/{userId}/{societyId}")
    MembershipResponse activeMembership(
        Authentication authentication,
        @PathVariable UUID userId,
        @PathVariable UUID societyId
    ) {
        // HTTP Basic is accepted by Identity only for its service principal; check the authority
        // here as well so a future filter-chain change cannot widen this internal contract.
        boolean serviceCall = authentication != null && authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch("ROLE_SERVICE"::equals);
        if (!serviceCall) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Service authentication required");
        }
        var membership = memberships.activeMembership(userId, societyId);
        return new MembershipResponse(membership.userId(), membership.societyId(), membership.unitNumber(), true);
    }

    record MembershipResponse(UUID userId, UUID societyId, String unitNumber, boolean active) {}
}
