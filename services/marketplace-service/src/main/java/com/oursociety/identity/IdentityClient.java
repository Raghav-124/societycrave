package com.oursociety.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Calls Identity for membership decisions; Marketplace deliberately does not mirror Identity-owned records. */
@Component
public class IdentityClient {
    private final RestClient client;

    public IdentityClient(
        RestClient.Builder builder,
        @Value("${app.identity-service-url}") String baseUrl,
        @Value("${app.internal.username}") String username,
        @Value("${app.internal.password}") String password
    ) {
        this.client = builder.baseUrl(baseUrl)
            .defaultHeaders(headers -> headers.setBasicAuth(username, password))
            .build();
    }

    public ActiveMembership requireActiveMembership(UUID userId, UUID societyId) {
        // Fail closed when Identity cannot confirm the membership; a cached or frontend claim
        // must never authorize a marketplace write.
        try {
            ActiveMembership membership = client.get()
                .uri("/api/internal/v1/memberships/{userId}/{societyId}", userId, societyId)
                .retrieve()
                .body(ActiveMembership.class);
            if (membership == null || !membership.active()
                || !userId.equals(membership.userId()) || !societyId.equals(membership.societyId())) {
                throw forbidden();
            }
            return membership;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404 || exception.getStatusCode().value() == 403) {
                throw forbidden();
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity service is unavailable");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity service is unavailable");
        }
    }

    /** Confirms a dedicated admin token against Identity on every admin request so revocation is immediate. */
    public void requireActiveAdmin(UUID accountId, int credentialVersion, String role, UUID sessionId) {
        try {
            AdminSessionStatus status = client.get()
                .uri(uri -> uri.path("/api/internal/v1/admin-sessions/{id}")
                    .queryParam("credentialVersion", credentialVersion).queryParam("role", role)
                    .queryParam("sessionId", sessionId)
                    .build(accountId))
                .retrieve().body(AdminSessionStatus.class);
            if (status == null || !status.active()) throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Administrative session is invalid or has been revoked");
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 403 || exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Administrative session is invalid or has been revoked");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Administrator authorization is temporarily unavailable");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Administrator authorization is temporarily unavailable");
        }
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Active society membership required");
    }

    public record ActiveMembership(UUID userId, UUID societyId, String unitNumber, boolean active) {}
    public record AdminSessionStatus(boolean active) {}
}
