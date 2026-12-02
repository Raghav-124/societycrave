package com.oursociety.admin;

import com.oursociety.adminaccount.AdminAccountRepository;
import com.oursociety.adminaccount.AdminAccountService;
import com.oursociety.membership.MembershipRepository;
import com.oursociety.society.SocietyRepository;
import com.oursociety.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminGlobalSearchControllerTest {
    @Test
    void marketplaceAdminCannotSearchIdentityResources() {
        AdminAccountService admins = mock(AdminAccountService.class);
        UserRepository users = mock(UserRepository.class);
        AdminAccountRepository accounts = mock(AdminAccountRepository.class);
        MembershipRepository memberships = mock(MembershipRepository.class);
        SocietyRepository societies = mock(SocietyRepository.class);
        AdminGlobalSearchController controller = new AdminGlobalSearchController(admins, accounts, users, memberships, societies);
        Jwt jwt = Jwt.withTokenValue("opaque-test-value").header("alg", "none").subject("marketplace-admin")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Super Admin required"))
            .when(admins).requireSuperAdmin(jwt);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class, () -> controller.search(jwt, "society"));
        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        verifyNoInteractions(users, accounts, memberships, societies);
    }

    @Test
    void rejectsShortQueriesBeforeRepositorySearch() {
        AdminAccountService admins = mock(AdminAccountService.class);
        UserRepository users = mock(UserRepository.class);
        AdminGlobalSearchController controller = new AdminGlobalSearchController(admins, mock(AdminAccountRepository.class), users,
            mock(MembershipRepository.class), mock(SocietyRepository.class));
        Jwt jwt = Jwt.withTokenValue("opaque-test-value").header("alg", "none").subject("admin")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();

        assertThrows(ResponseStatusException.class, () -> controller.search(jwt, "x"));
        verify(admins).requireSuperAdmin(jwt);
        verifyNoInteractions(users);
    }
}
