package com.oursociety.config;

import com.oursociety.auth.AccessTokenService;
import com.oursociety.auth.AuthController;
import com.oursociety.auth.AuthService;
import com.oursociety.membership.MembershipService;
import com.oursociety.user.ProfilePhotoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.mock.web.MockCookie;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, com.oursociety.adminaccount.AdminAuthController.class}, properties = {
    "app.internal.marketplace-username=service-test",
    "app.internal.marketplace-password=service-test-password",
    "app.frontend-origin=http://localhost:4200",
    "server.servlet.session.cookie.secure=true"
})
@Import({SecurityConfig.class, SecurityConfigLogoutTest.SecurityBeans.class})
class SecurityConfigLogoutTest {
    @Autowired private MockMvc mvc;
    @Autowired private CsrfTokenRepository csrfTokenRepository;
    @Autowired private com.oursociety.adminaccount.AdminAccountService adminAccountService;

    @Test
    void angularCookieTokenLogsOutAndClearsSessionAndMarketplaceCookie() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String firstToken = issueCsrfCookie();
        invalidateCsrfCookieAfterAuthentication(firstToken);
        String currentToken = issueCsrfCookie();

        var response = mvc.perform(post("/api/auth/logout")
                .session(session)
                .cookie(new MockCookie("SC-XSRF-TOKEN", currentToken))
                .header("X-XSRF-TOKEN", currentToken)
                .with(user("resident")))
            .andExpect(status().isNoContent())
            .andReturn().getResponse();

        assertThat(session.isInvalid()).isTrue();
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
            assertThat(cookie).contains("societycrave_marketplace=").contains("Max-Age=0"));
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
            assertThat(cookie).contains("SC_SESSION=").contains("Max-Age=0"));
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
            assertThat(cookie).contains("SC-XSRF-TOKEN=").contains("Max-Age=0"));
    }

    @Test
    void logoutStillRejectsMissingCsrfHeaderWithoutInvalidatingTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = issueCsrfCookie();

        mvc.perform(post("/api/auth/logout")
                .session(session)
                .cookie(new MockCookie("SC-XSRF-TOKEN", token))
                .with(user("resident")))
            .andExpect(status().isForbidden());

        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void csrfEndpointIssuesAndReissuesCookieAfterAuthenticationRotation() throws Exception {
        var firstResponse = mvc.perform(get("/api/auth/csrf"))
            .andExpect(status().isOk()).andReturn().getResponse();
        var initialCookie = firstResponse.getCookie("SC-XSRF-TOKEN");
        assertThat(initialCookie).isNotNull();
        String setCookie = firstResponse.getHeaders("Set-Cookie").stream()
            .filter(value -> value.startsWith("SC-XSRF-TOKEN="))
            .findFirst().orElseThrow();
        assertThat(setCookie).contains("Path=/", "Secure")
            .doesNotContain("HttpOnly", "Domain=");
        assertThat(initialCookie.getAttribute("SameSite")).isEqualTo("Lax");

        MockHttpServletRequest authenticationRequest = new MockHttpServletRequest();
        authenticationRequest.setCookies(new jakarta.servlet.http.Cookie("SC-XSRF-TOKEN", initialCookie.getValue()));
        MockHttpServletResponse authenticationResponse = new MockHttpServletResponse();
        new CsrfAuthenticationStrategy(csrfTokenRepository).onAuthentication(
            new TestingAuthenticationToken("resident", "unused", "ROLE_RESIDENT"),
            authenticationRequest, authenticationResponse);
        assertThat(authenticationResponse.getHeaders("Set-Cookie")).anySatisfy(cookie ->
            assertThat(cookie).contains("SC-XSRF-TOKEN=").contains("Max-Age=0"));

        var renewedResponse = mvc.perform(get("/api/auth/csrf"))
            .andExpect(status().isOk()).andReturn().getResponse();
        var renewedCookie = renewedResponse.getCookie("SC-XSRF-TOKEN");
        assertThat(renewedCookie).isNotNull();
        assertThat(renewedCookie.getValue()).isNotEqualTo(initialCookie.getValue());
    }

    @Test
    void logoutRejectsAHeaderThatDoesNotMatchTheScopedCookie() throws Exception {
        String token = issueCsrfCookie();
        mvc.perform(post("/api/auth/logout")
                .cookie(new MockCookie("SC-XSRF-TOKEN", token))
                .header("X-XSRF-TOKEN", "different-token")
                .with(user("resident")))
            .andExpect(status().isForbidden());
    }

    @Test
    void administratorPasswordLoginRequiresTheSameCsrfProtectionAsOtherMutations() throws Exception {
        var body = "{\"username\":\"root\",\"password\":\"not-logged\"}";
        mvc.perform(post("/api/admin/auth/login").contentType("application/json").content(body))
            .andExpect(status().isForbidden());

        String csrf = issueCsrfCookie();
        mvc.perform(post("/api/admin/auth/login").contentType("application/json").content(body)
                .cookie(new MockCookie("SC-XSRF-TOKEN", csrf)).header("X-XSRF-TOKEN", "mismatch"))
            .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminAccountService);
    }

    @Test
    void privateProfilePhotoRequiresAnAuthenticatedBrowserSession() throws Exception {
        mvc.perform(get("/api/auth/profile-photo")).andExpect(status().isUnauthorized());
    }

    @Test
    void profilePhotoRemovalStillRequiresCsrfProtection() throws Exception {
        mvc.perform(delete("/api/auth/profile-photo").with(user("resident")))
            .andExpect(status().isForbidden());
    }

    private String issueCsrfCookie() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf"))
            .andExpect(status().isOk()).andReturn().getResponse();
        return response.getCookie("SC-XSRF-TOKEN").getValue();
    }

    private void invalidateCsrfCookieAfterAuthentication(String token) {
        MockHttpServletRequest authenticationRequest = new MockHttpServletRequest();
        authenticationRequest.setCookies(new jakarta.servlet.http.Cookie("SC-XSRF-TOKEN", token));
        new CsrfAuthenticationStrategy(csrfTokenRepository).onAuthentication(
            new TestingAuthenticationToken("resident", "unused", "ROLE_RESIDENT"), authenticationRequest,
            new MockHttpServletResponse());
    }

    @TestConfiguration
    static class SecurityBeans {
        @Bean org.springframework.security.oauth2.server.resource.web.BearerTokenResolver adminCookieTokenResolver() {
            return new com.oursociety.adminaccount.AdminCookieTokenResolver("SC_ADMIN_TOKEN");
        }
        @Bean AuthService authService() { return org.mockito.Mockito.mock(AuthService.class); }
        @Bean MembershipService membershipService() { return org.mockito.Mockito.mock(MembershipService.class); }
        @Bean ProfilePhotoService profilePhotoService() { return org.mockito.Mockito.mock(ProfilePhotoService.class); }
        @Bean com.oursociety.adminaccount.AdminAccountService adminAccountService() {
            return org.mockito.Mockito.mock(com.oursociety.adminaccount.AdminAccountService.class);
        }
        @Bean com.oursociety.adminaccount.AdminTokenService adminTokenService() {
            return org.mockito.Mockito.mock(com.oursociety.adminaccount.AdminTokenService.class);
        }
        @Bean com.oursociety.adminaccount.AdminLoginRateLimiter adminLoginRateLimiter() {
            return org.mockito.Mockito.mock(com.oursociety.adminaccount.AdminLoginRateLimiter.class);
        }

        @Bean AccessTokenService accessTokenService() {
            return new AccessTokenService(
                org.mockito.Mockito.mock(JwtEncoder.class), "test-issuer", "societycrave_marketplace", "",
                Duration.ofMinutes(15), false);
        }

        @Bean AuthenticationSuccessHandler oauthSuccessHandler() { return (request, response, authentication) -> {}; }
        @Bean AuthenticationFailureHandler oauthFailureHandler() { return (request, response, exception) -> {}; }
        @Bean Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
            return jwt -> new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_RESIDENT")));
        }
        @Bean JwtDecoder jwtDecoder() { return token -> { throw new IllegalArgumentException("unused in logout test"); }; }
        @Bean ClientRegistrationRepository clientRegistrationRepository() {
            return org.mockito.Mockito.mock(ClientRegistrationRepository.class);
        }
    }
}
