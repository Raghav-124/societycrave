package com.oursociety.adminaccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminAccountServiceTest {
    private AdminAccountRepository accounts;
    private AdminAccountAuditRepository audit;
    private AdminSessionService sessions;
    private BCryptPasswordEncoder encoder;
    private AdminAccountService service;

    @BeforeEach void setUp() {
        accounts = mock(AdminAccountRepository.class);
        audit = mock(AdminAccountAuditRepository.class);
        sessions = mock(AdminSessionService.class);
        encoder = new BCryptPasswordEncoder(4);
        service = new AdminAccountService(accounts, encoder, audit, sessions);
    }

    @Test void bootstrapCreatesOneHashedSuperAdminAndRepeatedBootstrapNeverChangesPassword() {
        when(accounts.lockActiveByRole(AdminAccount.AdminRole.ADMIN)).thenReturn(List.of());
        when(accounts.findByUsername("root.operator")).thenReturn(Optional.empty());
        when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AdminAccount created = service.bootstrap("Root.Operator", "Secure-Initial-Password9!");
        assertThat(created.getRole()).isEqualTo(AdminAccount.AdminRole.ADMIN);
        assertThat(created.getPasswordHash()).isNotEqualTo("Secure-Initial-Password9!");
        assertThat(encoder.matches("Secure-Initial-Password9!", created.getPasswordHash())).isTrue();

        when(accounts.lockActiveByRole(AdminAccount.AdminRole.ADMIN)).thenReturn(List.of(created));
        AdminAccount again = service.bootstrap("root.operator", "Another-Password9!abc");
        assertThat(again.getPasswordHash()).isEqualTo(created.getPasswordHash());
        verify(accounts, times(1)).save(any());
    }

    @Test void bootstrapRejectsWeakPasswordsAndDuplicateBootstrapUsername() {
        assertThatThrownBy(() -> service.bootstrap("root", "weak"))
            .isInstanceOf(ResponseStatusException.class);
        when(accounts.lockActiveByRole(AdminAccount.AdminRole.ADMIN)).thenReturn(List.of());
        when(accounts.findByUsername("root.operator")).thenReturn(Optional.of(
            new AdminAccount("root.operator", "hash", AdminAccount.AdminRole.MARKETPLACE_ADMIN, true)));
        assertThatThrownBy(() -> service.bootstrap("root.operator", "Secure-Initial-Password9!"))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test void marketplaceAdminIsCreatedWithMandatoryPasswordChangeAndResetRevokesOldVersion() {
        AdminAccount superAdmin = new AdminAccount("root", encoder.encode("Initial-Admin-Password9!"), AdminAccount.AdminRole.ADMIN, false);
        AdminAccount target = new AdminAccount("market.operator", encoder.encode("Initial-Market-Password9!"),
            AdminAccount.AdminRole.MARKETPLACE_ADMIN, true);
        when(accounts.findById(superAdmin.getId())).thenReturn(Optional.of(superAdmin));
        when(sessions.active(superAdmin.getId(), superAdmin.getId(), 0)).thenReturn(true);
        when(accounts.findByUsername("market.operator")).thenReturn(Optional.empty());
        when(accounts.findByUsernameForUpdate("market.operator")).thenReturn(Optional.of(target));
        when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Jwt adminJwt = jwt(superAdmin, 0);

        AdminAccount created = service.createMarketplaceAdmin(adminJwt, "Market.Operator", "Temporary-Market9!Pass");
        assertThat(created.isMustChangePassword()).isTrue();
        assertThat(created.getRole()).isEqualTo(AdminAccount.AdminRole.MARKETPLACE_ADMIN);
        int oldVersion = created.getCredentialVersion();
        AdminAccount reset = service.resetMarketplacePassword(adminJwt, "market.operator", "Reset-Market9!Password");
        assertThat(reset.getCredentialVersion()).isEqualTo(oldVersion + 1);
        assertThat(reset.isMustChangePassword()).isTrue();
        assertThat(encoder.matches("Reset-Market9!Password", reset.getPasswordHash())).isTrue();
        assertThat(service.isMarketplaceSessionActive(reset.getId(), oldVersion, "MARKETPLACE_ADMIN", java.util.UUID.randomUUID())).isFalse();
    }

    @Test void inactiveAndPasswordChangeRequiredAccountsCannotUseMarketplaceSession() {
        AdminAccount account = new AdminAccount("market", encoder.encode("Reset-Market9!Password"),
            AdminAccount.AdminRole.MARKETPLACE_ADMIN, true);
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(sessions.active(any(java.util.UUID.class), eq(account.getId()), anyInt())).thenReturn(true);
        assertThat(service.isMarketplaceSessionActive(account.getId(), account.getCredentialVersion(), "MARKETPLACE_ADMIN", java.util.UUID.randomUUID())).isFalse();
        account.changePassword(encoder.encode("Permanent-Market9!Password"), false);
        assertThat(service.isMarketplaceSessionActive(account.getId(), account.getCredentialVersion(), "MARKETPLACE_ADMIN", java.util.UUID.randomUUID())).isTrue();
        account.setActive(false);
        assertThat(service.isMarketplaceSessionActive(account.getId(), account.getCredentialVersion(), "MARKETPLACE_ADMIN", java.util.UUID.randomUUID())).isFalse();
    }

    @Test void auditNeverReceivesPasswordInput() {
        when(accounts.lockActiveByRole(AdminAccount.AdminRole.ADMIN)).thenReturn(List.of());
        when(accounts.findByUsername("root.operator")).thenReturn(Optional.empty());
        when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.bootstrap("root.operator", "Secure-Initial-Password9!");
        var captor = org.mockito.ArgumentCaptor.forClass(AdminAccountAudit.class);
        verify(audit).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("BOOTSTRAP_CREATED");
        assertThat(captor.getValue().toString()).doesNotContain("Secure-Initial-Password9!");
    }

    private static Jwt jwt(AdminAccount account, int version) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("unit-test-token").header("alg", "HS256").subject(account.getId().toString())
            .claim("jti", account.getId().toString()).claim("token_use", "admin")
            .claim("roles", List.of("ADMIN")).claim("credential_version", version)
            .issuedAt(now).expiresAt(now.plusSeconds(300)).build();
    }
}
