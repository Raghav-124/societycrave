package com.oursociety.config;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;

import static org.assertj.core.api.Assertions.assertThat;

class SpaCsrfTokenRequestHandlerTest {
    private final SpaCsrfTokenRequestHandler handler = new SpaCsrfTokenRequestHandler();
    private final CsrfToken csrfToken = new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "cookie-token-value");

    @Test
    void acceptsRawCookieValueInAngularXsrfHeader() {
        HttpServletRequest request = new MockHttpServletRequest();
        ((MockHttpServletRequest) request).addHeader("X-XSRF-TOKEN", "cookie-token-value");

        assertThat(handler.resolveCsrfTokenValue(request, csrfToken)).isEqualTo("cookie-token-value");
    }

    @Test
    void retainsXorMaskedRequestParameterHandlingForForms() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        handler.handle(request, new MockHttpServletResponse(), () -> csrfToken);
        CsrfToken masked = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (masked == null) masked = (CsrfToken) request.getAttribute("_csrf");
        request.setParameter("_csrf", masked.getToken());

        assertThat(handler.resolveCsrfTokenValue(request, csrfToken)).isEqualTo("cookie-token-value");
    }
}
