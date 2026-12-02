package com.oursociety.adminaccount;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Issues an administrator-only cookie/token namespace, independent of customer OAuth state. */
@Service
public class AdminTokenService {
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final AdminSessionService sessions;
    private final String issuer;
    private final String cookieName;
    private final String cookieDomain;
    private final Duration ttl;
    private final boolean secure;

    public AdminTokenService(JwtEncoder encoder, JwtDecoder decoder, AdminSessionService sessions,
            @Value("${app.security.jwt.issuer}") String issuer,
            @Value("${app.admin-auth.cookie-name:SC_ADMIN_TOKEN}") String cookieName,
            @Value("${app.security.jwt.cookie-domain:}") String cookieDomain,
            @Value("${app.admin-auth.ttl:PT8H}") Duration ttl,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        this.encoder = encoder;
        this.decoder = decoder;
        this.sessions = sessions;
        this.issuer = issuer;
        this.cookieName = cookieName;
        this.cookieDomain = cookieDomain;
        this.ttl = ttl;
        this.secure = secure;
    }

    public void writeCookie(HttpServletResponse response, AdminAccount account) {
        Instant now = Instant.now();
        java.util.UUID sessionId = java.util.UUID.randomUUID();
        Instant expiresAt = now.plus(ttl);
        sessions.register(sessionId, account, expiresAt);
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
            JwtClaimsSet.builder().issuer(issuer).subject(account.getId().toString()).id(sessionId.toString())
                .audience(List.of("societycrave-marketplace", "societycrave-identity-admin"))
                .issuedAt(now).expiresAt(expiresAt).claim("token_use", "admin")
                .claim("scope", "admin").claim("roles", List.of(account.getRole().name()))
                .claim("credential_version", account.getCredentialVersion())
                .claim("must_change_password", account.isMustChangePassword()).build())).getTokenValue();
        response.addHeader("Set-Cookie", cookie(token, ttl).toString());
    }

    public void clearCookie(HttpServletResponse response) {
        response.addHeader("Set-Cookie", cookie("", Duration.ZERO).toString());
    }

    /** Revokes the request's session ID when its signed token is still valid, then always clears the browser cookie. */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        clearCookie(response);
        if (request.getCookies() == null) return;
        String presentedToken = null;
        for (Cookie cookie : request.getCookies()) {
            if (cookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                presentedToken = cookie.getValue();
                break;
            }
        }
        if (presentedToken == null) return;
        Jwt jwt;
        try {
            jwt = decoder.decode(presentedToken);
        } catch (org.springframework.security.oauth2.jwt.JwtException | IllegalArgumentException ignored) {
            // Clearing an expired or malformed cookie remains possible; no untrusted token ID is revoked.
            return;
        }
        if ("admin".equals(jwt.getClaimAsString("token_use")) && jwt.getId() != null) {
            sessions.revoke(java.util.UUID.fromString(jwt.getId()));
        }
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(cookieName, value)
            .httpOnly(true).secure(secure).sameSite("Strict").path("/api/admin").maxAge(maxAge);
        if (!cookieDomain.isBlank()) builder.domain(cookieDomain);
        return builder.build();
    }
}
