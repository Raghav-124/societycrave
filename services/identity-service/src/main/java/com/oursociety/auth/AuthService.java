package com.oursociety.auth;

import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Resolves Google OIDC subjects to customer users; administrators use a separate password account store. */
@Service
public class AuthService {
    public static final String LOCAL_TEST_PROVIDER = "dev41-test";
    public static final String LOCAL_TEST_ISSUER = "https://societycrave.local/dev41";
    private final UserRepository users;
    public AuthService(UserRepository users) { this.users = users; }

    @Transactional
    public User findOrCreateGoogleUser(OidcUser principal) {
        requireGoogleIssuer(principal);
        User user = users.findByProviderAndProviderSubject("google", principal.getSubject())
            .orElseGet(() -> createGoogleUserSafely(principal));
        user.updateProfile(principal.getEmail(), principal.getFullName());

        // Existing customer rows stay intact, but Google authentication never creates an admin identity.
        return user;
    }

    /** Resolves a session principal only against providers explicitly created by this application. */
    @Transactional
    public User findOrCreateAuthenticatedUser(OidcUser principal) {
        String provider = providerFor(principal);
        if ("google".equals(provider)) return findOrCreateGoogleUser(principal);
        return users.findByProviderAndProviderSubject(provider, principal.getSubject())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session user not found"));
    }

    private User createGoogleUserSafely(OidcUser principal) {
        try {
            return users.saveAndFlush(new User(
                "google",
                principal.getSubject(),
                principal.getEmail(),
                principal.getFullName()
            ));
        } catch (DataIntegrityViolationException exception) {
            return users.findByProviderAndProviderSubject("google", principal.getSubject())
                .orElseThrow(() -> exception);
        }
    }

    @Transactional(readOnly = true)
    public User requireAuthenticatedUser(OidcUser principal) {
        if (principal == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return users.findByProviderAndProviderSubject(providerFor(principal), principal.getSubject())
            .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.UNAUTHORIZED, "Session user not found"));
    }

    /** Retained for callers whose contracts specifically require a Google-backed account. */
    @Transactional(readOnly = true)
    public User requireGoogleUser(OidcUser principal) {
        requireGoogleIssuer(principal);
        return users.findByProviderAndProviderSubject("google", principal.getSubject())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session user not found"));
    }

    private static String providerFor(OidcUser principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        String issuer = principal.getIssuer() == null ? null : principal.getIssuer().toString();
        if ("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer)) return "google";
        if (LOCAL_TEST_ISSUER.equals(issuer)) return LOCAL_TEST_PROVIDER;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unsupported identity provider");
    }

    private static void requireGoogleIssuer(OidcUser principal) {
        if (principal == null || principal.getIssuer() == null
            || !("https://accounts.google.com".equals(principal.getIssuer().toString())
                || "accounts.google.com".equals(principal.getIssuer().toString()))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unsupported identity provider");
        }
    }

    @Transactional(readOnly = true)
    public User requireUser(UUID userId) {
        return users.findById(userId)
            .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "User not found"));
    }
}
