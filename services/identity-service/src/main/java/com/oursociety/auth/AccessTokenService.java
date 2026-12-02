package com.oursociety.auth;

import com.oursociety.user.User;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Issues the short-lived Marketplace token in an HttpOnly cookie; OAuth tokens stay in Identity. */
@Service
public class AccessTokenService {
    private final JwtEncoder encoder;
    private final String issuer;
    private final String cookieName;
    private final String cookieDomain;
    private final Duration timeToLive;
    private final boolean secureCookie;

    public AccessTokenService(
        JwtEncoder encoder,
        @Value("${app.security.jwt.issuer}") String issuer,
        @Value("${app.security.jwt.cookie-name}") String cookieName,
        @Value("${app.security.jwt.cookie-domain:}") String cookieDomain,
        @Value("${app.security.jwt.ttl}") Duration timeToLive,
        @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie
    ) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.cookieName = cookieName;
        this.cookieDomain = cookieDomain;
        this.timeToLive = timeToLive;
        this.secureCookie = secureCookie;
    }

    public String issue(User user) {
        // Keep the token's audience narrower than the identity session so other services cannot
        // accept it accidentally if they share the signing key.
        Instant issuedAt = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(user.getId().toString())
            .audience(List.of("societycrave-marketplace"))
            .issuedAt(issuedAt)
            .expiresAt(issuedAt.plus(timeToLive))
            .claim("scope", "marketplace")
            .claim("email", user.getEmail())
            .claim("roles", List.of("RESIDENT"))
            .build();
        return encoder.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    public void writeCookie(HttpServletResponse response, User user) {
        response.addHeader("Set-Cookie", accessCookie(issue(user), timeToLive).toString());
    }

    public void clearCookie(HttpServletResponse response) {
        response.addHeader("Set-Cookie", accessCookie("", Duration.ZERO).toString());
    }

    private ResponseCookie accessCookie(String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder cookie = ResponseCookie.from(cookieName, value)
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Lax")
            .path("/")
            .maxAge(maxAge);
        if (!cookieDomain.isBlank()) cookie.domain(cookieDomain);
        return cookie.build();
    }
}
