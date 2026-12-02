package com.oursociety.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class CookieBearerTokenResolverTest {
    @Test void adminRoutesUseOnlyTheDedicatedAdminCookie() {
        CookieBearerTokenResolver resolver = new CookieBearerTokenResolver("SC_ACCESS_TOKEN", "SC_ADMIN_TOKEN");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/admin/marketplace/orders");
        request.setCookies(new Cookie("SC_ACCESS_TOKEN", "customer"));
        assertThat(resolver.resolve(request)).isNull();
        request.setCookies(new Cookie("SC_ACCESS_TOKEN", "customer"), new Cookie("SC_ADMIN_TOKEN", "admin"));
        assertThat(resolver.resolve(request)).isEqualTo("admin");
    }

    @Test void customerRoutesContinueUsingTheCustomerCookie() {
        CookieBearerTokenResolver resolver = new CookieBearerTokenResolver("SC_ACCESS_TOKEN", "SC_ADMIN_TOKEN");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/orders");
        request.setCookies(new Cookie("SC_ACCESS_TOKEN", "customer"), new Cookie("SC_ADMIN_TOKEN", "admin"));
        assertThat(resolver.resolve(request)).isEqualTo("customer");
    }
}
