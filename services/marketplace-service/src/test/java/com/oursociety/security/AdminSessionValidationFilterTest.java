package com.oursociety.security;

import com.oursociety.identity.IdentityClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminSessionValidationFilterTest {
    private final IdentityClient identity = mock(IdentityClient.class);
    private final AdminSessionValidationFilter filter = new AdminSessionValidationFilter(identity);

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void activeDedicatedAdminSessionIsCheckedBeforeContinuing() throws Exception {
        UUID id = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(authentication(id, "ADMIN", 4, "admin"));
        AtomicBoolean continued = new AtomicBoolean();
        var response = invoke(continued);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(continued).isTrue();
        verify(identity).requireActiveAdmin(eq(id), eq(4), eq("ADMIN"), any());
    }

    @Test void legacyCustomerJwtCannotUseAnAdminRoute() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(authentication(UUID.randomUUID(), "ADMIN", 0, null));
        AtomicBoolean continued = new AtomicBoolean();
        var response = invoke(continued);
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(continued).isFalse();
        verifyNoInteractions(identity);
    }

    @Test void revokedSessionAndIdentityOutageFailClosed() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(authentication(UUID.randomUUID(), "MARKETPLACE_ADMIN", 7, "admin"));
        doThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "revoked"))
            .when(identity).requireActiveAdmin(any(), eq(7), eq("MARKETPLACE_ADMIN"), any());
        AtomicBoolean continued = new AtomicBoolean();
        assertThat(invoke(continued).getStatus()).isEqualTo(401);
        assertThat(continued).isFalse();

        SecurityContextHolder.clearContext();
        SecurityContextHolder.getContext().setAuthentication(authentication(UUID.randomUUID(), "ADMIN", 8, "admin"));
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "identity down"))
            .when(identity).requireActiveAdmin(any(), eq(8), eq("ADMIN"), any());
        assertThat(invoke(new AtomicBoolean()).getStatus()).isEqualTo(503);
    }

    private MockHttpServletResponse invoke(AtomicBoolean continued) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/admin/marketplace/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> continued.set(true));
        return response;
    }

    private static JwtAuthenticationToken authentication(UUID id, String role, int version, String tokenUse) {
        Instant now = Instant.now();
        var builder = Jwt.withTokenValue("test-token").header("alg", "HS256").subject(id.toString())
            .claim("jti", UUID.randomUUID().toString())
            .claim("roles", List.of(role)).claim("credential_version", version)
            .issuedAt(now).expiresAt(now.plusSeconds(60));
        if (tokenUse != null) builder.claim("token_use", tokenUse);
        Jwt jwt = builder.build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
