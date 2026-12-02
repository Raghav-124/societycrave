package com.oursociety.admin;

import com.oursociety.auth.AuthService;
import com.oursociety.adminaccount.AdminAccountService;
import com.oursociety.membership.MembershipService;
import com.oursociety.membership.SocietyMembership;
import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import com.oursociety.society.Society;
import com.oursociety.society.SocietyRepository;
import com.oursociety.society.ManualSocietyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/** Protects administrative changes with the current database role and writes the audit row in the same transaction. */
@RestController
@RequestMapping("/api/admin/identity")
public class IdentityAdminController {
    private final AuthService authService;
    private final UserRepository users;
    private final MembershipService memberships;
    private final SocietyRepository societies;
    private final IdentityAdminActionAuditRepository audit;
    private final ManualSocietyService manualSocieties;
    private final AdminAccountService adminAccounts;

    public IdentityAdminController(
        AuthService authService,
        UserRepository users,
        MembershipService memberships,
        SocietyRepository societies,
        IdentityAdminActionAuditRepository audit,
        ManualSocietyService manualSocieties,
        AdminAccountService adminAccounts
    ) {
        this.authService = authService;
        this.users = users;
        this.memberships = memberships;
        this.societies = societies;
        this.audit = audit;
        this.manualSocieties = manualSocieties;
        this.adminAccounts = adminAccounts;
    }

    @GetMapping("/users")
    @Transactional(readOnly = true)
    ResponseEntity<List<UserResponse>> users(@AuthenticationPrincipal Object principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q, @RequestParam(required = false) User.Role role) {
        requireAdmin(principal);
        return AdminPageSupport.response(users.searchForAdmin(pattern(q), role, AdminPageSupport.pageable(page, size))
            .map(UserResponse::from));
    }

    @PatchMapping("/users/{userId}/role")
    @Transactional
    UserResponse updateRole(
        @AuthenticationPrincipal Object principal,
        @PathVariable UUID userId,
        @Valid @RequestBody RoleRequest request
    ) {
        // Persist the role change and its audit entry atomically; a role update without its actor trail is incomplete.
        UUID adminId = requireAdmin(principal);
        User user = authService.requireUser(userId);
        if (request.role() != User.Role.RESIDENT) throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST, "Customer records cannot be assigned administrative roles");
        User.Role previous = user.getRole();
        user.setRole(request.role());
        audit.save(new IdentityAdminActionAudit(adminId, "USER_ROLE_UPDATED", "USER", userId.toString(),
            "from=" + previous.name() + "; to=" + request.role().name()));
        return UserResponse.from(user);
    }

    @GetMapping("/memberships")
    @Transactional(readOnly = true)
    ResponseEntity<List<SocietyMembershipResponse>> memberships(@AuthenticationPrincipal Object principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q, @RequestParam(required = false) SocietyMembership.Status status) {
        requireAdmin(principal);
        return AdminPageSupport.response(membershipsPage(q, status, page, size).map(SocietyMembershipResponse::from));
    }

    @GetMapping("/societies")
    @Transactional(readOnly = true)
    ResponseEntity<List<SocietyResponse>> societies(@AuthenticationPrincipal Object principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q) {
        requireAdmin(principal);
        return AdminPageSupport.response(societies.searchForAdmin(pattern(q), AdminPageSupport.pageable(page, size))
            .map(SocietyResponse::from));
    }

    @PatchMapping("/societies/{societyId}/moderation")
    @Transactional
    SocietyResponse moderateSociety(@AuthenticationPrincipal Object principal,@PathVariable UUID societyId,
            @Valid @RequestBody SocietyModerationRequest request) {
        UUID adminId=requireAdmin(principal);
        Society society=societies.findById(societyId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Society not found"));
        if(!"MANUAL".equals(society.getSource())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Only manual submissions can be moderated");
        society.setVerificationStatus(request.approved()?"ADMIN_APPROVED":"ADMIN_REJECTED");
        audit.save(new IdentityAdminActionAudit(adminId,"MANUAL_SOCIETY_MODERATED","SOCIETY",societyId.toString(),
            "status="+society.getVerificationStatus()));
        return SocietyResponse.from(society);
    }

    @GetMapping("/societies/{societyId}/duplicate-candidates")
    @Transactional(readOnly = true)
    List<com.oursociety.society.SocietyService.SocietyDiscovery> duplicateCandidates(
            @AuthenticationPrincipal Object principal, @PathVariable UUID societyId) {
        requireAdmin(principal);
        Society society = societies.findById(societyId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Society not found"));
        if (society.getLatitude() == null || society.getLongitude() == null) return List.of();
        return manualSocieties.candidates(society.getCity(), society.getName(), society.getLatitude(), society.getLongitude())
            .stream().filter(candidate -> !societyId.equals(candidate.id())).toList();
    }

    @GetMapping("/audit")
    @Transactional(readOnly = true)
    List<AuditResponse> audit(@AuthenticationPrincipal Object principal) {
        requireAdmin(principal);
        return audit.findTop100ByOrderByCreatedAtDesc().stream().map(AuditResponse::from).toList();
    }

    @PatchMapping("/memberships/{membershipId}/status")
    @Transactional
    SocietyMembershipResponse updateMembership(
        @AuthenticationPrincipal Object principal,
        @PathVariable UUID membershipId,
        @Valid @RequestBody MembershipStatusRequest request
    ) {
        UUID adminId = requireAdmin(principal);
        SocietyMembership updated = memberships.updateStatus(membershipId, request.status());
        audit.save(new IdentityAdminActionAudit(adminId, "MEMBERSHIP_STATUS_UPDATED", "MEMBERSHIP",
            membershipId.toString(), "to=" + request.status().name()));
        return SocietyMembershipResponse.from(updated);
    }

    /**
     * Identity's browser flow authenticates with the Google OAuth session, while
     * direct API calls may arrive with a validated application JWT. In both
     * cases the role check deliberately comes from the current database row.
     */
    private UUID requireAdmin(Object principal) {
        if (!(principal instanceof Jwt jwt)) throw new ResponseStatusException(
            HttpStatus.UNAUTHORIZED, "Dedicated administrator session required");
        return adminAccounts.requireSuperAdmin(jwt).getId();
    }

    private Page<SocietyMembership> membershipsPage(String q, SocietyMembership.Status status, int page, int size) {
        return memberships.pageForAdmin(pattern(q), status, AdminPageSupport.pageable(page, size));
    }

    private static String pattern(String query) {
        if (query == null || query.isBlank()) return null;
        if (query.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search text must be 128 characters or fewer");
        }
        return "%" + query.trim().toLowerCase(java.util.Locale.ROOT) + "%";
    }

    public record RoleRequest(@NotNull User.Role role) {}

    public record SocietyModerationRequest(@NotNull Boolean approved) {}

    public record SocietyResponse(UUID id,String name,String address,String locality,String city,String state,String pinCode,
                                  String source,String externalPlaceId,String verificationStatus,String residentialClassification,
                                  java.time.Instant createdAt,java.time.Instant updatedAt) {
        static SocietyResponse from(Society s){return new SocietyResponse(s.getId(),s.getName(),s.getAddress(),s.getLocality(),s.getCity(),s.getState(),s.getPinCode(),s.getSource(),s.getExternalPlaceId(),s.getVerificationStatus(),s.getResidentialClassification(),s.getCreatedAt(),s.getUpdatedAt());}
    }

    public record AuditResponse(UUID id, UUID actorUserId, String action, String targetType,
                                String targetId, String detail, java.time.Instant createdAt) {
        static AuditResponse from(IdentityAdminActionAudit item) {
            return new AuditResponse(item.getId(), item.getActorUserId(), item.getAction(), item.getTargetType(),
                item.getTargetId(), item.getDetail(), item.getCreatedAt());
        }
    }

    public record MembershipStatusRequest(
        @NotNull SocietyMembership.Status status
    ) {}

    public record UserResponse(
        UUID id, String email, String displayName, String role
    ) {
        static UserResponse from(User user) {
            return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().name()
            );
        }
    }

    public record SocietyMembershipResponse(
        UUID id,
        String status,
        UUID societyId,
        UUID userId,
        String userEmail,
        String userDisplayName,
        String societyName,
        String locality,
        String city,
        String unitNumber
    ) {
        static SocietyMembershipResponse from(SocietyMembership membership) {
            return new SocietyMembershipResponse(
                membership.getId(),
                membership.getStatus().name(),
                membership.getSociety().getId(),
                membership.getUser().getId(),
                membership.getUser().getEmail(),
                membership.getUser().getDisplayName(),
                membership.getSociety().getName(),
                membership.getSociety().getLocality(),
                membership.getSociety().getCity(),
                membership.getUnitNumber()
            );
        }
    }
}
