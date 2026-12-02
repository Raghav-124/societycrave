package com.oursociety.devtest;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.Locale;
import java.util.stream.Collectors;

/** Refuses unsafe flag/profile combinations before the service accepts requests. */
@Component
public class DevTestAuthStartupGuard {
    private final Environment environment;
    private final boolean enabled;

    public DevTestAuthStartupGuard(Environment environment,
                                   @Value("${app.dev-test-auth.enabled:false}") boolean enabled) {
        this.environment = environment;
        this.enabled = enabled;
    }

    @PostConstruct
    void validateBeforeServingRequests() {
        validate(enabled, Arrays.stream(environment.getActiveProfiles()).collect(Collectors.toSet()));
    }

    static void validate(boolean enabled, Set<String> activeProfiles) {
        if (!enabled) return;
        Set<String> normalized = activeProfiles.stream()
            .map(profile -> profile.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        // Requiring a single explicit profile also rejects unfamiliar production profile names.
        if (!normalized.equals(Set.of("local-test"))) {
            throw new IllegalStateException(
                "SC_DEV_TEST_AUTH_ENABLED requires the local-test profile by itself and is unavailable in production");
        }
    }
}
