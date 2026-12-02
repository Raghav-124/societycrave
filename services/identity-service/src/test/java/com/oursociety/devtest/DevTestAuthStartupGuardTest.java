package com.oursociety.devtest;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DevTestAuthStartupGuardTest {
    @Test
    void disabledFlagIsSafeForEveryProfile() {
        assertThatCode(() -> DevTestAuthStartupGuard.validate(false, Set.of("production"))).doesNotThrowAnyException();
    }

    @Test
    void explicitLocalProfileAndOptInAreRequired() {
        assertThatCode(() -> DevTestAuthStartupGuard.validate(true, Set.of("local-test"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> DevTestAuthStartupGuard.validate(true, Set.of("default")))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("local-test");
    }

    @Test
    void productionCannotStartWithTestAuthenticationEnabledEvenIfLocalProfileIsAlsoPresent() {
        assertThatThrownBy(() -> DevTestAuthStartupGuard.validate(true, Set.of("local-test", "prod")))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> DevTestAuthStartupGuard.validate(true, Set.of("production")))
            .isInstanceOf(IllegalStateException.class);
    }
}
