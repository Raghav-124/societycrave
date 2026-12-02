package com.oursociety.society;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists a provider-verified society under a PostgreSQL transaction-scoped identity lock. */
@Service
public class SocietyRegistrationService {
    private final EntityManager entityManager;
    private final SocietyRepository societies;

    public SocietyRegistrationService(EntityManager entityManager, SocietyRepository societies) {
        this.entityManager = entityManager;
        this.societies = societies;
    }

    @Transactional
    public Society register(ExternalSociety place) {
        String source = SocietyService.OPENSTREETMAP;
        String externalId = place.externalPlaceId();

        // The lock exists even before a row does, so simultaneous imports serialize without aborting a transaction.
        entityManager.createNativeQuery(
                "select pg_advisory_xact_lock(hashtext(:source), hashtext(:externalId))")
            .setParameter("source", source)
            .setParameter("externalId", externalId)
            .getSingleResult();

        return societies.findBySourceAndExternalPlaceId(source, externalId).orElseGet(() ->
            societies.save(new Society(place.name(), place.address(), place.locality(), place.city(), place.pinCode(),
                place.latitude(), place.longitude(), source, externalId,
                place.classification() == ResidentialClassification.AMBIGUOUS_APARTMENT
                    ? "RESIDENT_CONFIRMED" : "OSM_RESIDENTIAL",
                null, null, null, place.classification().name())));
    }
}
