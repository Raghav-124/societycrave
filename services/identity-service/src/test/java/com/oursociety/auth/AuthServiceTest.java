package com.oursociety.auth;

import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Optional;
import java.net.URL;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    @Test
    void unverifiedGoogleAccountRemainsAResident() {
        User user = new User("google", "google-subject", "admin@example.test", "Admin");
        UserRepository users = mock(UserRepository.class);
        OidcUser principal = mock(OidcUser.class);
        when(principal.getIssuer()).thenReturn(url("https://accounts.google.com"));
        when(principal.getSubject()).thenReturn("google-subject");
        when(principal.getEmail()).thenReturn("admin@example.test");
        when(principal.getFullName()).thenReturn("Admin");
        when(principal.getClaim("email_verified")).thenReturn(false);
        when(users.findByProviderAndProviderSubject("google", "google-subject")).thenReturn(Optional.of(user));

        User resolved = new AuthService(users).findOrCreateGoogleUser(principal);

        assertThat(resolved.getRole()).isEqualTo(User.Role.RESIDENT);
    }

    @Test
    void verifiedGoogleEmailDoesNotGrantAdministrativeRole() {
        User user = new User("google", "google-subject", "admin@example.test", "Admin");
        UserRepository users = mock(UserRepository.class);
        OidcUser principal = mock(OidcUser.class);
        when(principal.getIssuer()).thenReturn(url("https://accounts.google.com"));
        when(principal.getSubject()).thenReturn("google-subject");
        when(principal.getEmail()).thenReturn("admin@example.test");
        when(principal.getFullName()).thenReturn("Admin");
        when(principal.getClaim("email_verified")).thenReturn(true);
        when(users.findByProviderAndProviderSubject("google", "google-subject")).thenReturn(Optional.of(user));

        User resolved = new AuthService(users).findOrCreateGoogleUser(principal);

        assertThat(resolved.getRole()).isEqualTo(User.Role.RESIDENT);
    }

    @Test
    void localTestIssuerResolvesOnlyItsReservedProviderAndCannotBootstrapAdmin() {
        User user = new User(AuthService.LOCAL_TEST_PROVIDER, "resident", "dev41-resident@invalid.local", "Test Resident");
        UserRepository users = mock(UserRepository.class);
        OidcUser principal = mock(OidcUser.class);
        when(principal.getIssuer()).thenReturn(url(AuthService.LOCAL_TEST_ISSUER));
        when(principal.getSubject()).thenReturn("resident");
        when(principal.getEmail()).thenReturn("dev41-resident@invalid.local");
        when(principal.getFullName()).thenReturn("Test Resident");
        when(principal.getClaim("email_verified")).thenReturn(true);
        when(users.findByProviderAndProviderSubject(AuthService.LOCAL_TEST_PROVIDER, "resident"))
            .thenReturn(Optional.of(user));

        User resolved = new AuthService(users)
            .findOrCreateAuthenticatedUser(principal);

        assertThat(resolved).isSameAs(user);
        assertThat(resolved.getRole()).isEqualTo(User.Role.RESIDENT);
    }

    @Test
    void unrecognizedOidcIssuerCannotResolveAnyLocalIdentityProvider() {
        UserRepository users = mock(UserRepository.class);
        OidcUser principal = mock(OidcUser.class);
        when(principal.getIssuer()).thenReturn(url("https://attacker.invalid/issuer"));
        when(principal.getSubject()).thenReturn("resident");

        assertThatThrownBy(() -> new AuthService(users).requireAuthenticatedUser(principal))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        org.mockito.Mockito.verifyNoInteractions(users);
    }

    private static URL url(String value) {
        try { return new URL(value); }
        catch (java.net.MalformedURLException exception) { throw new IllegalArgumentException(exception); }
    }
}
