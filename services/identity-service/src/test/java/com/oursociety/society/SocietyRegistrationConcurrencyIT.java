package com.oursociety.society;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/** Opt-in test against the configured isolated PostgreSQL database; it removes only its unique fixture. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@EnabledIfSystemProperty(named = "societycrave.pgConcurrency", matches = "true")
class SocietyRegistrationConcurrencyIT {
    @Autowired private SocietyRegistrationService registration;
    @Autowired private SocietyRepository societies;
    @Autowired private PlatformTransactionManager transactionManager;

    private String externalId;

    @Test
    void concurrentImportsOfOneOsmIdentityReturnTheSameDatabaseRow() {
        externalId = "NODE:" + (1_000_000_000_000_000L + Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000_000L));
        ExternalSociety place = new ExternalSociety(externalId, "P3.6 temporary concurrency fixture",
            "Test address", "Test locality", "Test city", "UNKNOWN", 23.2, 77.4);

        List<CompletableFuture<UUID>> requests = java.util.stream.IntStream.range(0, 8)
            .mapToObj(ignored -> CompletableFuture.supplyAsync(() -> registration.register(place).getId()))
            .toList();
        List<UUID> ids = requests.stream().map(CompletableFuture::join).toList();

        assertThat(ids).hasSize(8).doesNotContainNull()
            .allSatisfy(id -> assertThat(id).isEqualTo(ids.get(0)));
        assertThat(societies.findBySourceAndExternalPlaceId(SocietyService.OPENSTREETMAP, externalId))
            .isPresent().get().extracting(Society::getName).isEqualTo(place.name());
    }

    @AfterEach
    void removeOnlyThisTestFixture() {
        if (externalId != null) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                societies.deleteBySourceAndExternalPlaceId(SocietyService.OPENSTREETMAP, externalId));
        }
    }
}
