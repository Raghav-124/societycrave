package com.oursociety.adminaccount;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AdminAuthControllerTest {
    @Test void successfulLoginWritesOnlyTheDedicatedHttpOnlyTokenCookie() {
        AdminAccountService accounts = mock(AdminAccountService.class);
        AdminTokenService tokens = mock(AdminTokenService.class);
        AdminLoginRateLimiter limiter = spy(new AdminLoginRateLimiter());
        AdminAccount account = new AdminAccount("root.operator", "hash", AdminAccount.AdminRole.ADMIN, false);
        when(accounts.authenticate("root.operator", "Strong-Password9!abc")).thenReturn(account);
        AdminAuthController controller = new AdminAuthController(accounts, tokens, limiter);
        MockHttpServletRequest request = new MockHttpServletRequest(); request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = controller.login(new AdminAuthController.LoginRequest("root.operator", "Strong-Password9!abc"), request, response);

        assertThat(result.username()).isEqualTo("root.operator");
        assertThat(result.role()).isEqualTo("ADMIN");
        assertThat(result.mustChangePassword()).isFalse();
        verify(tokens).writeCookie(response, account);
        verify(limiter).succeeded("root.operator", "127.0.0.1");
        verify(limiter, never()).failed(any(), any());
    }

    @Test void invalidCredentialsKeepGenericResponseAndAreAuditedAndThrottled() {
        AdminAccountService accounts = mock(AdminAccountService.class);
        AdminTokenService tokens = mock(AdminTokenService.class);
        AdminLoginRateLimiter limiter = spy(new AdminLoginRateLimiter());
        AdminAuthController controller = new AdminAuthController(accounts, tokens, limiter);
        when(accounts.authenticate("unknown", "wrong")).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED,
            "Invalid username or password"));
        MockHttpServletRequest request = new MockHttpServletRequest(); request.setRemoteAddr("127.0.0.2");

        assertThatThrownBy(() -> controller.login(new AdminAuthController.LoginRequest("unknown", "wrong"), request,
            new MockHttpServletResponse())).isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> {
                var response = (ResponseStatusException) error;
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
                assertThat(response.getReason()).isEqualTo("Invalid username or password");
            });

        verify(limiter).failed("unknown", "127.0.0.2");
        verify(accounts).recordLoginFailure("unknown");
        verifyNoInteractions(tokens);
    }
}
