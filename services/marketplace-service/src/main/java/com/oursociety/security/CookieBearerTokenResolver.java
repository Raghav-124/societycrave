package com.oursociety.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.stereotype.Component;

/** Reads Identity's HttpOnly access cookie while preserving standard Authorization-header support. */
@Component
public class CookieBearerTokenResolver implements BearerTokenResolver {
    private final DefaultBearerTokenResolver headerResolver = new DefaultBearerTokenResolver();
    private final String cookieName;
    private final String adminCookieName;

    public CookieBearerTokenResolver(@Value("${app.security.jwt.cookie-name}") String cookieName,
                                     @Value("${app.admin-auth.cookie-name:SC_ADMIN_TOKEN}") String adminCookieName) {
        this.cookieName = cookieName;
        this.adminCookieName = adminCookieName;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        String headerToken = headerResolver.resolve(request);
        if (headerToken != null) return headerToken;
        if (request.getCookies() == null) return null;
        String expectedCookie = request.getRequestURI().startsWith(request.getContextPath() + "/api/admin/")
            ? adminCookieName : cookieName;
        for (Cookie cookie : request.getCookies()) {
            if (expectedCookie.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
