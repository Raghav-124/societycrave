package com.oursociety.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oursociety.chef.Chef;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PaymentServiceTest {
    private PaymentRepository payments;
    private WebhookEventRepository webhookEvents;
    private FoodOrderRepository orders;
    private ListingRepository listings;
    private PaymentGateway gateway;
    private PaymentService service;
    private Listing listing;
    private FoodOrder order;
    private Payment payment;
    private UUID userId;
    private UUID orderId;
    private UUID listingId;

    @BeforeEach
    void setUp() {
        payments = mock(PaymentRepository.class);
        webhookEvents = mock(WebhookEventRepository.class);
        orders = mock(FoodOrderRepository.class);
        listings = mock(ListingRepository.class);
        gateway = mock(PaymentGateway.class);
        service = new PaymentService(payments, webhookEvents, orders, listings, gateway, new ObjectMapper(), mock(RefundService.class));

        userId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        listingId = UUID.randomUUID();
        Chef chef = new Chef(UUID.randomUUID(), UUID.randomUUID(), "Neighbour Chef", null, "Home cooking",
            "Indian", "Dinner", "Lobby pickup");
        listing = new Listing(chef, "Dinner", "Freshly made", 1200, 5, "Lobby");
        ReflectionTestUtils.setField(listing, "id", listingId);
        listing.reserve(2);
        order = new FoodOrder(userId, listing, 2, "A-402", FoodOrder.PaymentMethod.RAZORPAY);
        ReflectionTestUtils.setField(order, "id", orderId);
        payment = new Payment(order, Payment.Provider.RAZORPAY, "order_provider_1", 2400, Payment.Status.CREATED);

        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(payments.findByOrderId(orderId)).thenReturn(Optional.of(payment));
        when(payments.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(payment));
        when(payments.findByProviderOrderId("order_provider_1")).thenReturn(Optional.of(payment));
        when(gateway.verifyPaymentSignature(anyString(), anyString(), anyString())).thenReturn(true);
        when(gateway.verifyWebhookSignature(any(byte[].class), anyString())).thenReturn(true);
        when(gateway.fetchPayment("payment_provider_1")).thenReturn(
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2400, "INR", "captured"));
        when(webhookEvents.claimEvent(anyString(), eq("RAZORPAY"), anyString(), any(Instant.class))).thenReturn(1);
        when(payments.findByProviderOrderIdForUpdate("order_provider_1")).thenReturn(Optional.of(payment));
        when(listings.findByIdForUpdate(listingId)).thenReturn(Optional.of(listing));
    }

    @Test
    void verifiesProviderOrderAmountCurrencyAndCapturedStatusBeforeMarkingPaid() {
        Payment verified = service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "signature");

        assertThat(verified.getStatus()).isEqualTo(Payment.Status.CAPTURED);
        assertThat(verified.isSignatureVerified()).isTrue();
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PAID);
        assertThat(listing.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    void sameCapturedPaymentCanBeVerifiedAgainIdempotently() {
        service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "signature");

        Payment verifiedAgain = service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "signature");

        assertThat(verifiedAgain.getProviderPaymentId()).isEqualTo("payment_provider_1");
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PAID);
    }

    @Test
    void rejectsASecondCapturedPaymentForTheSameOrder() {
        payment.capture("payment_provider_1", true);

        assertThatThrownBy(() -> service.verify(userId, orderId, "order_provider_1", "payment_provider_2", "signature"))
            .isInstanceOf(ResponseStatusException.class);
        verify(gateway, never()).fetchPayment("payment_provider_2");
        assertThat(payment.getProviderPaymentId()).isEqualTo("payment_provider_1");
    }

    @ParameterizedTest
    @MethodSource("mismatchedProviderPayments")
    void doesNotMarkPaidWhenProviderDetailsDoNotMatch(PaymentGateway.ProviderPayment details) {
        when(gateway.fetchPayment("payment_provider_1")).thenReturn(details);

        assertThatThrownBy(() ->
            service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "signature"))
            .isInstanceOf(ResponseStatusException.class);
        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CREATED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
    }

    static Stream<PaymentGateway.ProviderPayment> mismatchedProviderPayments() {
        return Stream.of(
            new PaymentGateway.ProviderPayment("payment_provider_1", "another_order", 2400, "INR", "captured"),
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2399, "INR", "captured"),
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2400, "USD", "captured"),
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2400, "INR", "authorized")
        );
    }

    @Test
    void rejectsInvalidCheckoutSignatureBeforeQueryingProvider() {
        when(gateway.verifyPaymentSignature(anyString(), anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() ->
            service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "bad-signature"))
            .isInstanceOf(ResponseStatusException.class);

        verify(gateway, never()).fetchPayment(anyString());
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
    }

    @Test
    void residentCannotVerifyAnotherResidentsPayment() {
        assertThatThrownBy(() -> service.verify(UUID.randomUUID(), orderId,
            "order_provider_1", "payment_provider_1", "signature"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
        verify(gateway, never()).verifyPaymentSignature(anyString(), anyString(), anyString());
        verify(gateway, never()).fetchPayment(anyString());
    }

    @Test
    void rejectsPaymentWhenStoredAmountDoesNotMatchOrderSnapshotTotal() {
        ReflectionTestUtils.setField(order, "unitPricePaise", 1300);

        assertThatThrownBy(() ->
            service.verify(userId, orderId, "order_provider_1", "payment_provider_1", "signature"))
            .isInstanceOf(ResponseStatusException.class);
        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CREATED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
    }

    @Test
    void doesNotClaimOrApplyWebhookWithInvalidSignature() {
        when(gateway.verifyWebhookSignature(any(byte[].class), anyString())).thenReturn(false);

        assertThatThrownBy(() -> service.reconcileWebhook("event-1", "bad-signature", webhookBytes(capturedWebhook())))
            .isInstanceOf(ResponseStatusException.class);

        verify(webhookEvents, never()).claimEvent(anyString(), anyString(), anyString(), any());
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
    }

    @Test
    void duplicateCapturedWebhookIsAppliedOnlyOnce() {
        when(webhookEvents.claimEvent(anyString(), eq("RAZORPAY"), eq("event-1"), any(Instant.class)))
            .thenReturn(1, 0);

        service.reconcileWebhook("event-1", "valid-signature", webhookBytes(capturedWebhook()));
        service.reconcileWebhook("event-1", "valid-signature", webhookBytes(capturedWebhook()));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CAPTURED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PAID);
        verify(payments, times(1)).findByProviderOrderIdForUpdate("order_provider_1");
    }

    @Test
    void failedPaymentWebhookRestoresReservedInventoryAndCancelsOrder() {
        when(webhookEvents.claimEvent(anyString(), eq("RAZORPAY"), eq("failed-1"), any(Instant.class)))
            .thenReturn(1, 0);

        service.reconcileWebhook("failed-1", "valid-signature", webhookBytes(failedWebhook()));
        service.reconcileWebhook("failed-1", "valid-signature", webhookBytes(failedWebhook()));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.FAILED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.FAILED);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.CANCELLED);
        assertThat(listing.getReservedQuantity()).isZero();
        assertThat(listing.getAvailableQuantity()).isEqualTo(5);
        verify(listings, times(1)).findByIdForUpdate(listingId);
    }

    @Test
    void lateCapturedWebhookCannotReviveCancelledPaymentOrOrder() {
        payment.cancel();
        order.markPaymentFailed();
        order.transitionTo(FoodOrder.Status.CANCELLED);

        service.reconcileWebhook("late-capture-1", "valid-signature", webhookBytes(capturedWebhook()));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CANCELLED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.FAILED);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.CANCELLED);
    }

    @Test
    void expiresAbandonedOnlineOrderAndRestoresInventory() {
        when(gateway.fetchPaymentsForOrder("order_provider_1")).thenReturn(java.util.List.of());
        service.expirePendingPayment(orderId, Instant.now().plusSeconds(1));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CANCELLED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.FAILED);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.CANCELLED);
        assertThat(listing.getReservedQuantity()).isZero();
        assertThat(listing.getAvailableQuantity()).isEqualTo(5);
    }

    @Test
    void expiryReconciliationKeepsAProviderCapturedPaymentPaid() {
        when(gateway.fetchPaymentsForOrder("order_provider_1")).thenReturn(java.util.List.of(
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2400, "INR", "captured")));

        service.expirePendingPayment(orderId, Instant.now().plusSeconds(1));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CAPTURED);
        assertThat(payment.isSignatureVerified()).isFalse();
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.PLACED);
        assertThat(listing.getReservedQuantity()).isEqualTo(2);
        verify(listings, never()).findByIdForUpdate(listingId);
    }

    @Test
    void expiryLeavesInventoryReservedWhenProviderStateCannotBeReconciled() {
        when(gateway.fetchPaymentsForOrder("order_provider_1"))
            .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY, "unavailable"));

        service.expirePendingPayment(orderId, Instant.now().plusSeconds(1));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CREATED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.PLACED);
        assertThat(listing.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    void expiryLeavesInventoryReservedWhileProviderPaymentIsAuthorized() {
        when(gateway.fetchPaymentsForOrder("order_provider_1")).thenReturn(java.util.List.of(
            new PaymentGateway.ProviderPayment("payment_provider_1", "order_provider_1", 2400, "INR", "authorized")));

        service.expirePendingPayment(orderId, Instant.now().plusSeconds(1));

        assertThat(payment.getStatus()).isEqualTo(Payment.Status.CREATED);
        assertThat(order.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.PENDING);
        assertThat(order.getStatus()).isEqualTo(FoodOrder.Status.PLACED);
        assertThat(listing.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    void keepsCashOnPickupUnpaidUntilCollection() {
        FoodOrder cashOrder = new FoodOrder(userId, listing, 1, "A-402", FoodOrder.PaymentMethod.CASH_ON_PICKUP);
        ReflectionTestUtils.setField(cashOrder, "id", UUID.randomUUID());
        Payment cashPayment = new Payment(cashOrder, Payment.Provider.CASH, null, 1200, Payment.Status.CREATED);
        when(payments.findByOrderId(cashOrder.getId())).thenReturn(Optional.of(cashPayment));

        service.collectCash(cashOrder);

        assertThat(cashPayment.getStatus()).isEqualTo(Payment.Status.COLLECTED);
        assertThat(cashOrder.getPaymentStatus()).isEqualTo(FoodOrder.PaymentStatus.COLLECTED);
    }

    private static String capturedWebhook() {
        return """
            {"event":"payment.captured","payload":{"payment":{"entity":{
              "id":"payment_provider_1","order_id":"order_provider_1",
              "amount":2400,"currency":"INR","status":"captured"
            }}}}
            """;
    }

    private static String failedWebhook() {
        return """
            {"event":"payment.failed","payload":{"payment":{"entity":{
              "id":"payment_provider_1","order_id":"order_provider_1",
              "amount":2400,"currency":"INR","status":"failed"
            }}}}
            """;
    }

    private static byte[] webhookBytes(String payload) {
        return payload.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
