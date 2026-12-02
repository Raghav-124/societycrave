package com.oursociety.payment;

import java.util.UUID;

/** Provider boundary uses paise and returns only fields the application must reconcile. */
public interface PaymentGateway {
    String createOrder(UUID orderId, int amountPaise);
    boolean verifyPaymentSignature(String providerOrderId, String providerPaymentId, String signature);
    boolean verifyWebhookSignature(byte[] rawPayload, String signature);
    ProviderPayment fetchPayment(String providerPaymentId);
    java.util.List<ProviderPayment> fetchPaymentsForOrder(String providerOrderId);
    RefundResponse requestRefund(String providerPaymentId, long amountPaise, String idempotencyKey);

    default String publicKeyId() {
        return null;
    }

    record ProviderPayment(String providerPaymentId, String providerOrderId, int amountPaise, String currency, String status) {}
    record RefundResponse(String providerRefundId, long amountPaise, String currency, String status) {}
}
