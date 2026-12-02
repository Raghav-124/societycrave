package com.oursociety.adminaccount;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class AdminLoginRateLimiterTest {
    @Test void throttlesOnlyTheSameSocketAddressAndUsernameAndAllowsAValidLoginToResetIt() {
        AdminLoginRateLimiter limiter = new AdminLoginRateLimiter();
        for (int attempt = 0; attempt < 5; attempt++) limiter.failed("Root", "127.0.0.1");
        assertThatThrownBy(() -> limiter.check("root", "127.0.0.1"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> org.assertj.core.api.Assertions.assertThat(
                ((ResponseStatusException) error).getStatusCode().value()).isEqualTo(429));
        assertThatCode(() -> limiter.check("root", "127.0.0.2")).doesNotThrowAnyException();
        limiter.succeeded("root", "127.0.0.1");
        assertThatCode(() -> limiter.check("root", "127.0.0.1")).doesNotThrowAnyException();
    }
}
