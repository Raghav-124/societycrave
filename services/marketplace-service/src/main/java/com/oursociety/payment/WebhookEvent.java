package com.oursociety.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Unique event claim lets webhook delivery retries reconcile payment state at most once. */
@Entity
@Table(name = "societycrave_payment_webhook_events", uniqueConstraints =
    @UniqueConstraint(name = "uk_sc_marketplace_webhook_event", columnNames = {"provider", "provider_event_id"}))
public class WebhookEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @Column(nullable = false, length = 32) private String provider;
    @Column(name = "provider_event_id", nullable = false, length = 255) private String providerEventId;
    @Column(name = "received_at", nullable = false) private Instant receivedAt = Instant.now();

    protected WebhookEvent() {}
    public WebhookEvent(String provider, String providerEventId) {
        this.provider = provider;
        this.providerEventId = providerEventId;
    }
}
