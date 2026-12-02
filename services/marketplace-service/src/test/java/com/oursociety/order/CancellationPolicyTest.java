package com.oursociety.order;

import com.oursociety.chef.Chef;
import com.oursociety.listing.Listing;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CancellationPolicyTest {
    private final CancellationPolicy policy = new CancellationPolicy("v1", 5, 25, 80);
    private final Instant acceptedAt = Instant.parse("2026-11-30T10:00:00Z");

    @Test void cancellationBeforeAcceptanceIsFree() {
        FoodOrder order = order(24_000, 1, FoodOrder.PaymentStatus.PAID);
        order.applyCancellationPolicy(policy.snapshot());
        var quote = policy.quote(order, acceptedAt);
        assertTrue(quote.cancellable());
        assertEquals(0, quote.chargePaise());
        assertEquals(24_000, quote.refundablePaise());
    }

    @Test void acceptedOrderHasFreeWindowAtExactFiveMinuteBoundary() {
        FoodOrder order = policyOrder(24_000);
        var quote = policy.quote(order, acceptedAt.plus(5, ChronoUnit.MINUTES));
        assertEquals(0, quote.chargePaise());
        assertEquals(acceptedAt.plus(5, ChronoUnit.MINUTES), quote.freeCancellationDeadline());
    }

    @Test void acceptedOrderChargesTwentyFivePercentAfterTheWindowWithPaiseRounding() {
        FoodOrder order = policyOrder(102);
        var quote = policy.quote(order, acceptedAt.plus(5, ChronoUnit.MINUTES).plusNanos(1));
        assertEquals(26, quote.chargePaise());
        assertEquals(76, quote.refundablePaise());
    }

    @Test void readyStateOverridesFreeWindowAndCalculatesEightyPercent() {
        FoodOrder order = policyOrder(24_000);
        order.transitionTo(FoodOrder.Status.PREPARING);
        order.transitionTo(FoodOrder.Status.READY_FOR_PICKUP);
        var quote = policy.quote(order, acceptedAt.plus(1, ChronoUnit.MINUTES));
        assertEquals(19_200, quote.chargePaise());
        assertEquals(4_800, quote.refundablePaise());
        assertEquals(80, quote.chargePercent());
    }

    @Test void oldOrdersDoNotReceiveTheNewChargeAndCannotCancelAfterPreparation() {
        FoodOrder oldOrder = order(24_000, 1, FoodOrder.PaymentStatus.PAID);
        assertEquals(0, policy.quote(oldOrder, acceptedAt).chargePaise());
        oldOrder.transitionTo(FoodOrder.Status.ACCEPTED);
        oldOrder.transitionTo(FoodOrder.Status.PREPARING);
        assertFalse(policy.quote(oldOrder, acceptedAt).cancellable());
    }

    @Test void fulfilledOrdersCannotBeCancelled() {
        FoodOrder order=policyOrder(24_000);
        order.transitionTo(FoodOrder.Status.PREPARING);
        order.transitionTo(FoodOrder.Status.READY_FOR_PICKUP);
        order.transitionTo(FoodOrder.Status.FULFILLED);
        assertFalse(policy.quote(order,acceptedAt.plus(30,ChronoUnit.MINUTES)).cancellable());
    }

    @Test void transitionRecordsActualStageTimestampsOnlyOnce() {
        FoodOrder order = order(500, 1, FoodOrder.PaymentStatus.UNPAID);
        order.transitionTo(FoodOrder.Status.ACCEPTED);
        Instant firstAccepted = order.getAcceptedAt();
        order.transitionTo(FoodOrder.Status.PREPARING);
        order.transitionTo(FoodOrder.Status.READY_FOR_PICKUP);
        assertNotNull(order.getAcceptedAt());
        assertNotNull(order.getPreparingAt());
        assertNotNull(order.getReadyForPickupAt());
        assertNull(order.getFulfilledAt());
        assertEquals(firstAccepted, order.getAcceptedAt());
    }

    private FoodOrder policyOrder(int pricePaise) {
        FoodOrder order = order(pricePaise, 1, FoodOrder.PaymentStatus.PAID);
        order.applyCancellationPolicy(policy.snapshot());
        ReflectionTestUtils.setField(order, "acceptedAt", acceptedAt);
        order.transitionTo(FoodOrder.Status.ACCEPTED);
        ReflectionTestUtils.setField(order, "acceptedAt", acceptedAt);
        return order;
    }

    private FoodOrder order(int pricePaise, int quantity, FoodOrder.PaymentStatus paymentStatus) {
        UUID society = UUID.randomUUID();
        Chef chef = new Chef(UUID.randomUUID(), society, "Home chef", null, "Home cooking", "Indian", "Meals", "Lobby");
        Listing listing = new Listing(chef, "Meal", "Fresh", pricePaise, 4, "Lobby");
        FoodOrder order = new FoodOrder(UUID.randomUUID(), listing, quantity, "A-101", FoodOrder.PaymentMethod.RAZORPAY);
        if (paymentStatus == FoodOrder.PaymentStatus.PAID) order.markPaid();
        return order;
    }
}
