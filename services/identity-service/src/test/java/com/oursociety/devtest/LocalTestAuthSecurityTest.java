package com.oursociety.devtest;

import com.oursociety.auth.AccessTokenService;
import com.oursociety.auth.AuthController;
import com.oursociety.auth.AuthService;
import com.oursociety.config.SecurityConfig;
import com.oursociety.membership.MembershipService;
import com.oursociety.membership.SocietyMembership;
import com.oursociety.user.ProfilePhotoService;
import com.oursociety.user.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, LocalTestAuthController.class}, properties = {
    "app.dev-test-auth.enabled=true",
    "app.internal.marketplace-username=service-test",
    "app.internal.marketplace-password=service-test-password",
    "app.frontend-origin=http://localhost:4200"
})
@ActiveProfiles("local-test")
@Import({SecurityConfig.class, LocalTestAuthService.class, LocalTestAuthSecurityTest.Beans.class})
class LocalTestAuthSecurityTest {
    @Autowired private MockMvc mvc;
    @Autowired private LocalTestFixtureService fixtures;
    @Autowired private AuthService auth;
    @Autowired private MembershipService memberships;
    @Autowired private ProfilePhotoService photos;
    @Autowired private org.springframework.security.oauth2.jwt.JwtDecoder decoder;

    private User resident;
    private User chef;

    @BeforeEach
    void configureFixtures() {
        reset(fixtures, auth, memberships, photos);
        resident = user("resident", "dev41-resident@invalid.local", "Test Resident");
        chef = user("chef", "dev41-chef@invalid.local", "Test Chef");
        when(fixtures.user(LocalTestFixtureService.TestIdentity.RESIDENT)).thenReturn(resident);
        when(fixtures.user(LocalTestFixtureService.TestIdentity.CHEF)).thenReturn(chef);
        when(auth.findOrCreateAuthenticatedUser(any(OidcUser.class))).thenAnswer(invocation ->
            "chef".equals(((OidcUser) invocation.getArgument(0)).getSubject()) ? chef : resident);
        SocietyMembership activeMembership = mock(SocietyMembership.class);
        when(activeMembership.getStatus()).thenReturn(SocietyMembership.Status.ACTIVE);
        when(memberships.membershipsFor(any(OidcUser.class))).thenReturn(List.of(activeMembership));
        when(photos.view(any(OidcUser.class), org.mockito.ArgumentMatchers.nullable(String.class))).thenAnswer(invocation -> {
            OidcUser principal = invocation.getArgument(0);
            User user = "chef".equals(principal.getSubject()) ? chef : resident;
            return new ProfilePhotoService.ProfileView(user, null, null, null, false);
        });
    }

    @Test
    void localLoginUsesCsrfRotatesTokensAndCreatesAnOrdinaryResidentSession() throws Exception {
        Login residentLogin = login(LocalTestFixtureService.TestIdentity.RESIDENT);
        assertThat(residentLogin.result().getResponse().getStatus()).isEqualTo(204);
        Cookie accessCookie = residentLogin.result().getResponse().getCookie("SC_ACCESS_TOKEN");
        assertThat(accessCookie).isNotNull().matches(cookie -> cookie.isHttpOnly());
        Jwt issued = decoder.decode(accessCookie.getValue());
        assertThat(issued.getSubject()).isEqualTo(resident.getId().toString());
        assertThat(issued.getClaimAsStringList("roles")).containsExactly("RESIDENT");
        assertThat(residentLogin.result().getResponse().getHeaders("Set-Cookie"))
            .anySatisfy(cookie -> assertThat(cookie).contains("SC-XSRF-TOKEN=").contains("Max-Age=0"));

        MvcResult current = mvc.perform(get("/api/auth/me").session(residentLogin.session()))
            .andExpect(status().isOk()).andReturn();
        assertThat(current.getResponse().getContentAsString()).contains("Test Resident", "ACTIVE_MEMBERSHIP");
        assertThat(current.getRequest().getSession(false)).isSameAs(residentLogin.session());
    }

    @Test
    void residentAndChefLoginsHaveSeparateUserIdsAndIndependentSessions() throws Exception {
        Login residentLogin = login(LocalTestFixtureService.TestIdentity.RESIDENT);
        Login chefLogin = login(LocalTestFixtureService.TestIdentity.CHEF);

        assertThat(resident.getId()).isNotEqualTo(chef.getId());
        assertThat(residentLogin.session().getId()).isNotEqualTo(chefLogin.session().getId());
        assertThat(mvc.perform(get("/api/auth/me").session(residentLogin.session()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Test Resident");
        assertThat(mvc.perform(get("/api/auth/me").session(chefLogin.session()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Test Chef");
        assertThat(chef.getRole()).isEqualTo(User.Role.RESIDENT);
        Cookie chefAccess = chefLogin.result().getResponse().getCookie("SC_ACCESS_TOKEN");
        assertThat(decoder.decode(chefAccess.getValue()).getClaimAsStringList("roles")).containsExactly("RESIDENT");
    }

    @Test
    void localLoginRejectsMissingAndMismatchedCsrfTokens() throws Exception {
        mvc.perform(post("/api/dev/test-auth/login").contentType("application/json")
                .content("{\"identity\":\"RESIDENT\"}").with(request -> {
                    request.setRemoteAddr("127.0.0.1"); return request;
                }))
            .andExpect(status().isForbidden());

        Cookie token = csrfCookie();
        mvc.perform(post("/api/dev/test-auth/login").cookie(token).header("X-XSRF-TOKEN", "not-the-cookie")
                .contentType("application/json").content("{\"identity\":\"RESIDENT\"}").with(request -> {
                    request.setRemoteAddr("127.0.0.1"); return request;
                }))
            .andExpect(status().isForbidden());
        verify(fixtures, never()).user(any());
    }

    @Test
    void localLoginRejectsNonLoopbackPeerEvenWhenForwardedHeadersClaimLocality() throws Exception {
        Cookie token = csrfCookie();
        mvc.perform(post("/api/dev/test-auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .header("X-Forwarded-For", "127.0.0.1")
                .contentType("application/json").content("{\"identity\":\"RESIDENT\"}").with(request -> {
                    request.setRemoteAddr("198.51.100.23"); return request;
                }))
            .andExpect(status().isForbidden());
        verify(fixtures, never()).user(any());
    }

    @Test
    void invalidIdentityIsRejectedAndLogoutInvalidatesTheLocalSession() throws Exception {
        Cookie token = csrfCookie();
        mvc.perform(post("/api/dev/test-auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .contentType("application/json").content("{\"identity\":\"ADMIN\"}").with(request -> {
                    request.setRemoteAddr("127.0.0.1"); return request;
                }))
            .andExpect(status().isBadRequest());

        Login login = login(LocalTestFixtureService.TestIdentity.CHEF);
        MvcResult freshCsrf = mvc.perform(get("/api/auth/csrf").session(login.session()))
            .andExpect(status().isOk()).andReturn();
        Cookie logoutToken = freshCsrf.getResponse().getCookie("SC-XSRF-TOKEN");
        assertThat(logoutToken).isNotNull();
        var logoutResponse = mvc.perform(post("/api/auth/logout").session(login.session())
                .cookie(logoutToken).header("X-XSRF-TOKEN", logoutToken.getValue()))
            .andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(login.session().isInvalid()).isTrue();
        assertThat(logoutResponse.getHeaders("Set-Cookie"))
            .anySatisfy(cookie -> assertThat(cookie).contains("SC_ACCESS_TOKEN=").contains("Max-Age=0"));
    }

    @Test
    void aFreshTestLoginWorksAfterThePreviousTestSessionWasLoggedOut() throws Exception {
        Login first = login(LocalTestFixtureService.TestIdentity.RESIDENT);
        Cookie token = mvc.perform(get("/api/auth/csrf").session(first.session()))
            .andReturn().getResponse().getCookie("SC-XSRF-TOKEN");
        mvc.perform(post("/api/auth/logout").session(first.session()).cookie(token)
                .header("X-XSRF-TOKEN", token.getValue())).andExpect(status().isNoContent());

        Login second = login(LocalTestFixtureService.TestIdentity.CHEF);
        assertThat(mvc.perform(get("/api/auth/me").session(second.session()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Test Chef");
    }

    private Login login(LocalTestFixtureService.TestIdentity identity) throws Exception {
        Cookie token = csrfCookie();
        MvcResult result = mvc.perform(post("/api/dev/test-auth/login")
                .cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .contentType("application/json").content("{\"identity\":\"" + identity.name() + "\"}")
                .with(request -> { request.setRemoteAddr("127.0.0.1"); return request; }))
            .andExpect(status().isNoContent()).andReturn();
        return new Login((MockHttpSession) result.getRequest().getSession(false), result);
    }

    private Cookie csrfCookie() throws Exception {
        return mvc.perform(get("/api/auth/csrf").with(request -> {
                request.setRemoteAddr("127.0.0.1"); return request;
            }))
            .andExpect(status().isOk()).andReturn().getResponse().getCookie("SC-XSRF-TOKEN");
    }

    private static User user(String subject, String email, String name) {
        User user = new User(AuthService.LOCAL_TEST_PROVIDER, subject, email, name);
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private record Login(MockHttpSession session, MvcResult result) {}

    @TestConfiguration
    static class Beans {
        @Bean org.springframework.security.oauth2.server.resource.web.BearerTokenResolver adminCookieTokenResolver() {
            return new com.oursociety.adminaccount.AdminCookieTokenResolver("SC_ADMIN_TOKEN");
        }
        @Bean LocalTestFixtureService fixtures() { return mock(LocalTestFixtureService.class); }
        @Bean AuthService authService() { return mock(AuthService.class); }
        @Bean MembershipService membershipService() { return mock(MembershipService.class); }
        @Bean ProfilePhotoService profilePhotoService() { return mock(ProfilePhotoService.class); }
        @Bean SecretKey dev41TestKey() {
            return new SecretKeySpec("DEV41-test-only-signing-key-not-a-credential".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        }
        @Bean JwtEncoder jwtEncoder(SecretKey dev41TestKey) {
            return new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                new com.nimbusds.jose.jwk.source.ImmutableSecret<>(dev41TestKey));
        }
        @Bean AccessTokenService accessTokenService(JwtEncoder jwtEncoder) {
            return new AccessTokenService(jwtEncoder, "http://localhost:8081", "SC_ACCESS_TOKEN", "",
                Duration.ofMinutes(15), false);
        }
        @Bean AuthenticationSuccessHandler oauthSuccessHandler() { return (request, response, auth) -> {}; }
        @Bean AuthenticationFailureHandler oauthFailureHandler() { return (request, response, exception) -> {}; }
        @Bean Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
            return jwt -> new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_RESIDENT")));
        }
        @Bean org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder(SecretKey dev41TestKey) {
            return org.springframework.security.oauth2.jwt.NimbusJwtDecoder.withSecretKey(dev41TestKey)
                .macAlgorithm(MacAlgorithm.HS256).build();
        }
        @Bean ClientRegistrationRepository clientRegistrationRepository() {
            return mock(ClientRegistrationRepository.class);
        }
    }
}
