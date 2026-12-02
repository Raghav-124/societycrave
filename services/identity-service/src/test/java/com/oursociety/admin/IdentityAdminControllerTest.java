package com.oursociety.admin;

import com.oursociety.auth.AuthService;
import com.oursociety.adminaccount.AdminAccount;
import com.oursociety.adminaccount.AdminAccountService;
import com.oursociety.membership.MembershipService;
import com.oursociety.membership.SocietyMembership;
import com.oursociety.society.Society;
import com.oursociety.society.SocietyRepository;
import com.oursociety.society.ManualSocietyService;
import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class IdentityAdminControllerTest {

    private AuthService authService;
    private UserRepository users;
    private MembershipService memberships;
    private SocietyRepository societies;
    private IdentityAdminActionAuditRepository audit;
    private AdminAccountService adminAccounts;
    private IdentityAdminController controller;

    private final UUID adminId = UUID.randomUUID();
    private final UUID residentId = UUID.randomUUID();
    private final UUID marketplaceAdminId = UUID.randomUUID();
    private final UUID targetUserId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        users = mock(UserRepository.class);
        memberships = mock(MembershipService.class);
        societies = mock(SocietyRepository.class);
        audit = mock(IdentityAdminActionAuditRepository.class);
        adminAccounts = mock(AdminAccountService.class);
        AdminAccount superAdmin = new AdminAccount("root-admin", "not-returned", AdminAccount.AdminRole.ADMIN, false);
        when(adminAccounts.requireSuperAdmin(any(Jwt.class))).thenAnswer(invocation -> {
            Jwt token = invocation.getArgument(0);
            List<String> roles = token.getClaimAsStringList("roles");
            if (!"admin".equals(token.getClaimAsString("token_use"))) {
                throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Dedicated admin session required");
            }
            if (roles == null || !roles.contains("ADMIN")) {
                throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Super Admin required");
            }
            if (token.getSubject().equals(adminId.toString())) return superAdmin;
            throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Session revoked");
        });

        controller = new IdentityAdminController(
            authService, users, memberships, societies, audit, mock(ManualSocietyService.class), adminAccounts
        );
    }

    private Jwt jwt(UUID userId) {
        Instant now = Instant.now();
        boolean superAdmin = userId.equals(adminId);
        boolean marketplaceAdmin = userId.equals(marketplaceAdminId);
        var builder = Jwt.withTokenValue("test-token")
            .header("alg", "HS256")
            .subject(userId.toString())
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300));
        if (superAdmin || marketplaceAdmin) builder.claim("token_use", "admin")
            .claim("roles", List.of(superAdmin ? "ADMIN" : "MARKETPLACE_ADMIN"))
            .claim("credential_version", 0);
        else builder.claim("roles", List.of("RESIDENT"));
        return builder.build();
    }

    private User adminUser() {
        User user = new User("google", "admin-subject",
            "admin@example.com", "Admin");
        user.setRole(User.Role.ADMIN);
        return user;
    }

    private User residentUser() {
        return new User("google", "resident-subject",
            "resident@example.com", "Resident");
    }

    private User marketplaceAdminUser() {
        User user = new User("google", "marketplace-admin-subject",
            "marketplace-admin@example.com", "Marketplace admin");
        user.setRole(User.Role.MARKETPLACE_ADMIN);
        return user;
    }

    private SocietyMembership membership(SocietyMembership.Status status) {
        SocietyMembership membership = mock(SocietyMembership.class);
        Society society = mock(Society.class);
        User user = mock(User.class);
        when(membership.getId()).thenReturn(membershipId);
        when(membership.getStatus()).thenReturn(status);
        when(membership.getSociety()).thenReturn(society);
        when(membership.getUser()).thenReturn(user);
        when(society.getId()).thenReturn(UUID.randomUUID());
        when(society.getName()).thenReturn("Maple Court");
        when(society.getLocality()).thenReturn("North");
        when(society.getCity()).thenReturn("Pune");
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.getEmail()).thenReturn("resident@example.com");
        when(user.getDisplayName()).thenReturn("Resident");
        when(membership.getUnitNumber()).thenReturn("A-402");
        return membership;
    }

    @Test
    void adminCanListUsers() {
        when(authService.requireUser(adminId)).thenReturn(adminUser());
        when(users.searchForAdmin(any(), any(), any())).thenReturn(new PageImpl<>(List.of()));

        assertTrue(controller.users(jwt(adminId), 0, 50, null, null).getBody().isEmpty());

        verify(users).searchForAdmin(any(), any(), any());
    }

    @Test
    void identityAdminRejectsOutOfRangePageSizesBeforeQueryingRows() {
        when(authService.requireUser(adminId)).thenReturn(adminUser());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> controller.users(jwt(adminId), 0, 101, null, null));

        assertEquals(400, exception.getStatusCode().value());
        verify(users, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void identityAdminReceivesSearchRoleAndPaginationMetadata() {
        when(authService.requireUser(adminId)).thenReturn(adminUser());
        when(users.searchForAdmin(org.mockito.ArgumentMatchers.eq("%alice%"),
            org.mockito.ArgumentMatchers.eq(User.Role.ADMIN), any()))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 10), 12));

        var response = controller.users(jwt(adminId), 1, 10, " Alice ", User.Role.ADMIN);

        assertTrue(response.getBody().isEmpty());
        assertEquals("1", response.getHeaders().getFirst("X-Page"));
        assertEquals("12", response.getHeaders().getFirst("X-Total-Elements"));
        assertEquals("2", response.getHeaders().getFirst("X-Total-Pages"));
        verify(users).searchForAdmin(org.mockito.ArgumentMatchers.eq("%alice%"),
            org.mockito.ArgumentMatchers.eq(User.Role.ADMIN), any());
    }

    @Test
    void identityAdminBoundsSearchText() {
        when(authService.requireUser(adminId)).thenReturn(adminUser());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> controller.users(jwt(adminId), 0, 50, "x".repeat(129), null));

        assertEquals(400, exception.getStatusCode().value());
        verify(users, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void residentCannotListUsers() {
        when(authService.requireUser(residentId)).thenReturn(residentUser());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.users(jwt(residentId), 0, 50, null, null)
        );

        assertEquals(401, exception.getStatusCode().value());
        verify(users, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void marketplaceAdminCannotListIdentityUsers() {
        when(authService.requireUser(marketplaceAdminId)).thenReturn(marketplaceAdminUser());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.users(jwt(marketplaceAdminId), 0, 50, null, null)
        );

        assertEquals(403, exception.getStatusCode().value());
        verify(users, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void customerAccountCannotBePromotedToAdminRole() {
        User target = residentUser();
        when(authService.requireUser(targetUserId)).thenReturn(target);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> controller.updateRole(
            jwt(adminId), targetUserId, new IdentityAdminController.RoleRequest(User.Role.MARKETPLACE_ADMIN)));

        assertEquals(400, exception.getStatusCode().value());
        assertEquals(User.Role.RESIDENT, target.getRole());
        verify(authService).requireUser(targetUserId);
        verify(audit, never()).save(any(IdentityAdminActionAudit.class));
    }

    @Test
    void nonAdminCannotUpdateUserRole() {
        when(authService.requireUser(residentId)).thenReturn(residentUser());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.updateRole(
                jwt(residentId), targetUserId,
                new IdentityAdminController.RoleRequest(User.Role.ADMIN)
            )
        );

        assertEquals(401, exception.getStatusCode().value());
        verify(authService, never()).requireUser(targetUserId);
    }

    @Test
    void adminCanListMemberships() {
        SocietyMembership item = membership(SocietyMembership.Status.ACTIVE);
        when(authService.requireUser(adminId)).thenReturn(adminUser());
        when(memberships.pageForAdmin(any(), any(), any())).thenReturn(new PageImpl<>(List.of(item)));

        var response = controller.memberships(jwt(adminId), 0, 50, null, null).getBody();

        assertEquals(1, response.size());
        assertEquals("ACTIVE", response.get(0).status());
        assertEquals("Maple Court", response.get(0).societyName());
    }

    @Test
    void adminCanUpdateMembershipStatus() {
        SocietyMembership item = membership(SocietyMembership.Status.REJECTED);
        when(authService.requireUser(adminId)).thenReturn(adminUser());
        when(memberships.updateStatus(membershipId, SocietyMembership.Status.REJECTED)).thenReturn(item);

        var response = controller.updateMembership(
            jwt(adminId), membershipId,
            new IdentityAdminController.MembershipStatusRequest(SocietyMembership.Status.REJECTED)
        );

        assertEquals("REJECTED", response.status());
        verify(memberships).updateStatus(membershipId, SocietyMembership.Status.REJECTED);
    }

    @Test
    void nonAdminCannotUpdateMembershipStatus() {
        when(authService.requireUser(residentId)).thenReturn(residentUser());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.updateMembership(
                jwt(residentId), membershipId,
                new IdentityAdminController.MembershipStatusRequest(SocietyMembership.Status.ACTIVE)
            )
        );

        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(memberships);
    }

    @Test
    void revokedAdminPrivilegeWinsOverAnOldAdminJwtClaim() {
        Instant now = Instant.now();
        Jwt oldAdminJwt = Jwt.withTokenValue("test-token")
            .header("alg", "HS256")
            .subject(residentId.toString())
            .claim("roles", List.of("ADMIN"))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();
        when(authService.requireUser(residentId)).thenReturn(residentUser());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.users(oldAdminJwt, 0, 50, null, null)
        );

        assertEquals(401, exception.getStatusCode().value());
        verify(users, never()).searchForAdmin(any(), any(), any());
    }

    @Test
    void oauthSessionCannotAccessIdentityAdministration() {
        OidcUser principal = mock(OidcUser.class);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> controller.users(principal, 0, 50, null, null));
        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(users);
    }

    @Test
    void missingJwtIsRejected() {
        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.users(null, 0, 50, null, null)
        );

        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(authService, users);
    }

    @Test
    void invalidJwtSubjectIsRejected() {
        Instant now = Instant.now();
        Jwt invalidJwt = Jwt.withTokenValue("test-token")
            .header("alg", "HS256")
            .subject("not-a-uuid")
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.users(invalidJwt, 0, 50, null, null)
        );

        assertEquals(401, exception.getStatusCode().value());
        verifyNoInteractions(authService, users);
    }
}
