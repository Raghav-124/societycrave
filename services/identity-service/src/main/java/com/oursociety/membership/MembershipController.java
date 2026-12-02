package com.oursociety.membership;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/memberships")
public class MembershipController {
    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @PostMapping
    MembershipResponse join(
        @AuthenticationPrincipal OidcUser principal,
        @Valid @RequestBody JoinRequest request
    ) {
        return MembershipResponse.from(membershipService.join(principal, request.societyId(), request.unitNumber()));
    }

    @GetMapping("/me")
    List<MembershipResponse> me(@AuthenticationPrincipal OidcUser principal) {
        return membershipService.membershipsFor(principal).stream().map(MembershipResponse::from).toList();
    }

    @GetMapping("/active")
    List<MembershipResponse> active(@AuthenticationPrincipal OidcUser principal) {
        return membershipService.membershipsFor(principal).stream()
            .filter(membership -> membership.getStatus() == SocietyMembership.Status.ACTIVE)
            .map(MembershipResponse::from)
            .toList();
    }

    public record JoinRequest(
        @NotNull UUID societyId,
        @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 /-]*$") String unitNumber,
        @AssertTrue boolean selfDeclared
    ) {}

    public record MembershipResponse(
        UUID id,
        String status,
        UUID societyId,
        String societyName,
        String locality,
        String city,
        String unitNumber
    ) {
        static MembershipResponse from(SocietyMembership membership) {
            var society = membership.getSociety();
            return new MembershipResponse(membership.getId(), membership.getStatus().name(), society.getId(),
                society.getName(), society.getLocality(), society.getCity(), membership.getUnitNumber());
        }
    }
}
