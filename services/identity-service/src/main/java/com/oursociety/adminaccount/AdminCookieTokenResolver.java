package com.oursociety.adminaccount;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.stereotype.Component;

/** Reads the isolated admin cookie only on admin routes; Google browser sessions remain separate. */
@Component
public class AdminCookieTokenResolver implements BearerTokenResolver {
    private final DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();
    private final String cookieName;

    public AdminCookieTokenResolver(@Value("${app.admin-auth.cookie-name:SC_ADMIN_TOKEN}") String cookieName) {
        this.cookieName = cookieName;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri.endsWith("/api/admin/auth/login") || uri.endsWith("/api/admin/auth/logout")) return null;
        String token = header.resolve(request);
        if (token != null) return token;
        if (!uri.startsWith(request.getContextPath() + "/api/admin/")
            || request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if (cookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
