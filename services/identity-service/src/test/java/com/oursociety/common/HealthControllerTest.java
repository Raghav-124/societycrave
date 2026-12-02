package com.oursociety.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {
    @Test
    void exposesOnlyServiceNameAndLiveness() {
        assertThat(new HealthController().health())
            .containsEntry("service", "identity-service")
            .containsEntry("status", "UP")
            .hasSize(2);
    }
}
