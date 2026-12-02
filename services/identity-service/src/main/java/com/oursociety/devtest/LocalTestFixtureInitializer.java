package com.oursociety.devtest;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("local-test")
@ConditionalOnProperty(name = "app.dev-test-auth.enabled", havingValue = "true")
class LocalTestFixtureInitializer {
    @Bean
    ApplicationRunner initializeDev41Fixtures(LocalTestFixtureService fixtures) {
        return args -> fixtures.initialize();
    }
}
