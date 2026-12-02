package com.oursociety.devtest;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class DevTestAuthRegistrationTest {
    @Test
    void controllerIsNotRegisteredWithoutTheOptInFlagEvenUnderLocalProfile() {
        try (var context = createContext("local-test", null)) {
            assertThat(context.containsBean("localTestAuthController")).isFalse();
        }
    }

    @Test
    void controllerIsNotRegisteredOutsideLocalTestEvenWhenFlagIsSet() {
        try (var context = createContext(null, true)) {
            assertThat(context.containsBean("localTestAuthController")).isFalse();
        }
    }

    @Test
    void productionProfileNeverRegistersTheDevelopmentController() {
        try (var context = createContext("production", false)) {
            assertThat(context.containsBean("localTestAuthController")).isFalse();
        }
    }

    @Test
    void controllerIsRegisteredOnlyForExplicitLocalProfileAndOptIn() {
        try (var context = createContext("local-test", true)) {
            assertThat(context.containsBean("localTestAuthController")).isTrue();
        }
    }

    private static AnnotationConfigApplicationContext createContext(String profile, Boolean enabled) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        if (profile != null) context.getEnvironment().setActiveProfiles(profile);
        if (enabled != null) context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("dev41-test", Map.of(
            "app.dev-test-auth.enabled", Boolean.toString(enabled))));
        context.registerBean(LocalTestAuthService.class, () -> mock(LocalTestAuthService.class));
        context.register(LocalTestAuthController.class);
        context.refresh();
        return context;
    }
}
