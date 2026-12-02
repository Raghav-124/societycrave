package com.oursociety.devtest;

import com.oursociety.auth.AccessTokenService;
import com.oursociety.auth.AuthService;
import com.oursociety.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Creates a normal OIDC browser session for one fixed local fixture identity. */
@Service
@Profile("local-test")
@ConditionalOnProperty(name = "app.dev-test-auth.enabled", havingValue = "true")
public class LocalTestAuthService {
    private final LocalTestFixtureService fixtures;
    private final AccessTokenService accessTokens;
    private final SecurityContextRepository securityContexts;
    private final CsrfAuthenticationStrategy csrfAuthentication;

    public LocalTestAuthService(LocalTestFixtureService fixtures, AccessTokenService accessTokens,
                                SecurityContextRepository securityContexts, CsrfTokenRepository csrfTokens) {
        this.fixtures = fixtures;
        this.accessTokens = accessTokens;
        this.securityContexts = securityContexts;
        this.csrfAuthentication = new CsrfAuthenticationStrategy(csrfTokens);
    }

    public void login(LocalTestFixtureService.TestIdentity identity,
                      HttpServletRequest request, HttpServletResponse response) {
        User user = fixtures.user(identity);
        if (!AuthService.LOCAL_TEST_PROVIDER.equals(user.getProvider()) || user.getRole() != User.Role.RESIDENT) {
            throw new IllegalStateException("DEV-41 test identity is outside the resident fixture policy");
        }

        OidcUser principal = principal(identity);
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
            principal, principal.getAuthorities(), "local-test");

        // Rotate a previous browser session before replacing its authenticated identity.
        request.getSession(true);
        new ChangeSessionIdAuthenticationStrategy().onAuthentication(authentication, request, response);
        csrfAuthentication.onAuthentication(authentication, request, response);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        securityContexts.saveContext(context, request, response);
        accessTokens.writeCookie(response, user);
        response.setHeader("Cache-Control", "no-store");
    }

    private static OidcUser principal(LocalTestFixtureService.TestIdentity identity) {
        Instant issuedAt = Instant.now();
        Map<String, Object> claims = Map.of(
            "iss", AuthService.LOCAL_TEST_ISSUER,
            "sub", identity.subject(),
            "aud", List.of("societycrave-local-test"),
            "iat", issuedAt,
            "exp", issuedAt.plusSeconds(3600),
            "email", identity.email(),
            "email_verified", false,
            "name", identity.displayName());
        OidcIdToken token = new OidcIdToken("dev41-local-session", issuedAt, issuedAt.plusSeconds(3600), claims);
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "sub");
    }
}
