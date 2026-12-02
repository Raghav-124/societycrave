package com.oursociety.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {
    boolean existsByProviderAndProviderEventId(String provider, String providerEventId);

    @Modifying
    @Query(value = """
        INSERT IGNORE INTO societycrave_payment_webhook_events
            (id, provider, provider_event_id, received_at)
        VALUES (:id, :provider, :eventId, :receivedAt)
        """, nativeQuery = true)
    int claimEvent(
        @Param("id") String id,
        @Param("provider") String provider,
        @Param("eventId") String eventId,
        @Param("receivedAt") Instant receivedAt
    );
}
