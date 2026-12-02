package com.oursociety.security;

import com.oursociety.identity.IdentityClient;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Enforces Identity-owned administrator status and credential-version revocation before admin controllers run. */
@Component
public class AdminSessionValidationFilter extends OncePerRequestFilter {
    private final IdentityClient identity;

    public AdminSessionValidationFilter(IdentityClient identity) { this.identity = identity; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            chain.doFilter(request, response);
            return;
        }
        var jwt = jwtAuthentication.getToken();
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (!"admin".equals(jwt.getClaimAsString("token_use")) || roles == null || roles.size() != 1
            || !("ADMIN".equals(roles.get(0)) || "MARKETPLACE_ADMIN".equals(roles.get(0)))) {
            response.sendError(HttpStatus.FORBIDDEN.value());
            return;
        }
        try {
            UUID accountId = UUID.fromString(jwt.getSubject());
            Object claim = jwt.getClaim("credential_version");
            UUID sessionId = UUID.fromString(jwt.getId());
            if (!(claim instanceof Number version)) { response.sendError(HttpStatus.UNAUTHORIZED.value()); return; }
            identity.requireActiveAdmin(accountId, version.intValue(), roles.get(0), sessionId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            response.sendError(HttpStatus.UNAUTHORIZED.value());
            return;
        } catch (org.springframework.web.server.ResponseStatusException exception) {
            response.sendError(exception.getStatusCode().value());
            return;
        }
        chain.doFilter(request, response);
    }
}
