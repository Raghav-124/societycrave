package com.oursociety.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/** Keeps Razorpay HTTP calls and signature handling behind the server-side payment boundary. */
@Component
public class RazorpayGateway implements PaymentGateway {
    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final boolean testMode;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;

    public RazorpayGateway(
        RestClient.Builder builder,
        ObjectMapper objectMapper,
        @Value("${app.razorpay.enabled:false}") boolean enabled,
        @Value("${app.razorpay.test-mode:true}") boolean testMode,
        @Value("${app.razorpay.base-url:https://api.razorpay.com}") String baseUrl,
        @Value("${app.razorpay.key-id:}") String keyId,
        @Value("${app.razorpay.key-secret:}") String keySecret,
        @Value("${app.razorpay.webhook-secret:}") String webhookSecret
    ) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.testMode = testMode;
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        this.client = builder.baseUrl(baseUrl)
            .defaultHeaders(headers -> headers.setBasicAuth(keyId, keySecret))
            .build();
    }

    @Override
    public String createOrder(UUID orderId, int amountPaise) {
        requireConfigured();
        try {
            JsonNode response = client.post()
                .uri("/v1/orders")
                .body(Map.of(
                    "amount", amountPaise,
                    "currency", "INR",
                    "receipt", "societycrave-" + orderId
                ))
                .retrieve()
                .body(JsonNode.class);
            String providerOrderId = response == null ? null : response.path("id").asText(null);
            if (providerOrderId == null || providerOrderId.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay did not return an order id");
            }
            return providerOrderId;
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay order creation failed");
        }
    }

    @Override
    public boolean verifyPaymentSignature(String providerOrderId, String providerPaymentId, String signature) {
        if (keySecret.isBlank() || providerOrderId == null || providerPaymentId == null || signature == null) return false;
        return constantTimeMatches(providerOrderId + "|" + providerPaymentId, signature, keySecret);
    }

    @Override
    public boolean verifyWebhookSignature(byte[] rawPayload, String signature) {
        if (webhookSecret.isBlank() || rawPayload == null || signature == null) return false;
        return constantTimeMatches(rawPayload, signature, webhookSecret);
    }

    @Override
    public ProviderPayment fetchPayment(String providerPaymentId) {
        requireConfigured();
        if (providerPaymentId == null || providerPaymentId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provider payment id is required");
        }
        try {
            JsonNode response = client.get()
                .uri("/v1/payments/{paymentId}", providerPaymentId)
                .retrieve()
                .body(JsonNode.class);
            JsonNode amount = response == null ? null : response.get("amount");
            if (response == null || amount == null || !amount.isIntegralNumber() || !amount.canConvertToInt()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay returned incomplete payment details");
            }
            return new ProviderPayment(
                response.path("id").asText(null),
                response.path("order_id").asText(null),
                amount.intValue(),
                response.path("currency").asText(null),
                response.path("status").asText(null)
            );
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay payment lookup failed");
        }
    }

    @Override
    public java.util.List<ProviderPayment> fetchPaymentsForOrder(String providerOrderId) {
        requireConfigured();
        if (providerOrderId == null || providerOrderId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provider order id is required");
        }
        try {
            JsonNode response = client.get()
                .uri("/v1/orders/{orderId}/payments", providerOrderId)
                .retrieve()
                .body(JsonNode.class);
            JsonNode items = response == null ? null : response.path("items");
            if (items == null || !items.isArray()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay order payment list is incomplete");
            }
            java.util.List<ProviderPayment> providerPayments = new java.util.ArrayList<>();
            for (JsonNode item : items) {
                JsonNode amount = item.get("amount");
                if (amount == null || !amount.isIntegralNumber() || !amount.canConvertToInt()) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay order payment amount is invalid");
                }
                providerPayments.add(new ProviderPayment(item.path("id").asText(null), item.path("order_id").asText(null),
                    amount.intValue(), item.path("currency").asText(null), item.path("status").asText(null)));
            }
            return java.util.List.copyOf(providerPayments);
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay order payment lookup failed");
        }
    }

    @Override
    public RefundResponse requestRefund(String providerPaymentId, long amountPaise, String idempotencyKey) {
        requireConfigured();
        if (providerPaymentId == null || providerPaymentId.isBlank() || amountPaise < 1
            || amountPaise > Integer.MAX_VALUE || idempotencyKey == null
            || !idempotencyKey.matches("[A-Za-z0-9_-]{10,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Refund request is invalid");
        }
        try {
            JsonNode response = client.post()
                .uri("/v1/payments/{paymentId}/refund", providerPaymentId)
                .header("X-Refund-Idempotency", idempotencyKey)
                .body(Map.of("amount", amountPaise, "receipt", idempotencyKey))
                .retrieve().body(JsonNode.class);
            if (response == null || response.path("id").asText("").isBlank()
                || !providerPaymentId.equals(response.path("payment_id").asText(null))
                || response.path("amount").asLong(-1) != amountPaise
                || !"INR".equals(response.path("currency").asText())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay refund details did not match");
            }
            return new RefundResponse(response.path("id").asText(), amountPaise, "INR", response.path("status").asText("pending"));
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay refund request could not be confirmed");
        }
    }

    @Override
    public String publicKeyId() {
        return keyId;
    }

    public boolean isTestMode() { return testMode; }

    private void requireConfigured() {
        // The key prefix is a second guard: a mistaken test-mode flag cannot authorize live money movement.
        if (!enabled || !testMode || !keyId.startsWith("rzp_test_") || keySecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Razorpay test mode is not configured; use cash on pickup");
        }
    }

    private static boolean constantTimeMatches(String payload, String expectedSignature, String secret) {
        return constantTimeMatches(payload.getBytes(StandardCharsets.UTF_8), expectedSignature, secret);
    }

    private static boolean constantTimeMatches(byte[] payload, String expectedSignature, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] actual = mac.doFinal(payload);
            byte[] expected = HexFormat.of().parseHex(expectedSignature);
            return MessageDigest.isEqual(actual, expected);
        } catch (IllegalArgumentException | java.security.GeneralSecurityException exception) {
            return false;
        }
    }
}
