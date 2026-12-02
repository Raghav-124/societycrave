package com.oursociety.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Defines the versioned, per-order cancellation terms and calculates quotes in integer paise. */
@Component
public class CancellationPolicy {
    private final String version;
    private final int freeWindowMinutes;
    private final int afterWindowPercent;
    private final int readyPercent;

    public CancellationPolicy(
            @Value("${app.cancellation.version:v1}") String version,
            @Value("${app.cancellation.free-window-minutes:5}") int freeWindowMinutes,
            @Value("${app.cancellation.after-window-percent:25}") int afterWindowPercent,
            @Value("${app.cancellation.ready-percent:80}") int readyPercent) {
        if (version == null || version.isBlank() || version.length() > 32 || freeWindowMinutes < 0 || freeWindowMinutes > 1440
                || afterWindowPercent < 0 || afterWindowPercent > 100
                || readyPercent < 0 || readyPercent > 100) {
            throw new IllegalArgumentException("Cancellation policy configuration is invalid");
        }
        this.version = version.trim();
        this.freeWindowMinutes = freeWindowMinutes;
        this.afterWindowPercent = afterWindowPercent;
        this.readyPercent = readyPercent;
    }

    public Snapshot snapshot() {
        return new Snapshot(version, freeWindowMinutes, afterWindowPercent, readyPercent);
    }

    /** Applies the saved order terms; legacy orders retain their former zero-charge cancellation rule. */
    public Quote quote(FoodOrder order, Instant now) {
        if (order.getStatus() == FoodOrder.Status.FULFILLED || order.getStatus() == FoodOrder.Status.CANCELLED
                || order.getPaymentStatus() == FoodOrder.PaymentStatus.COLLECTED) {
            return Quote.unavailable("This order can no longer be cancelled.");
        }
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.RAZORPAY
                && order.getPaymentStatus() == FoodOrder.PaymentStatus.PENDING) {
            return Quote.unavailable("Online payment is still pending reconciliation.");
        }
        Snapshot saved = order.getCancellationPolicyVersion() == null ? null : new Snapshot(
                order.getCancellationPolicyVersion(), order.getCancellationFreeWindowMinutes(),
                order.getCancellationAfterWindowPercent(), order.getCancellationReadyPercent());
        if (saved != null && (saved.freeWindowMinutes() == null || saved.afterWindowPercent() == null || saved.readyPercent() == null)) {
            return Quote.unavailable("The saved cancellation terms are incomplete. Contact support before cancelling.");
        }
        if (saved == null && order.getStatus() != FoodOrder.Status.PLACED && order.getStatus() != FoodOrder.Status.ACCEPTED) {
            return Quote.unavailable("This older order can only be cancelled before preparation starts.");
        }
        if (saved != null && order.getStatus() != FoodOrder.Status.PLACED && order.getAcceptedAt() == null) {
            return Quote.unavailable("The order acceptance time is unavailable, so its cancellation charge cannot be calculated safely.");
        }
        if (saved != null && order.getStatus() == FoodOrder.Status.READY_FOR_PICKUP && order.getReadyForPickupAt() == null) {
            return Quote.unavailable("The ready-for-pickup time is unavailable, so its cancellation charge cannot be calculated safely.");
        }
        Instant freeDeadline = order.getAcceptedAt() == null || saved == null
                ? null : order.getAcceptedAt().plus(saved.freeWindowMinutes(), ChronoUnit.MINUTES);
        int percent = 0;
        String reason = saved == null ? "Legacy order cancellation has no cancellation charge." : "Cancellation before acceptance is free.";
        if (saved != null && order.getStatus() == FoodOrder.Status.READY_FOR_PICKUP) {
            percent = saved.readyPercent();
            reason = "The order is ready for pickup.";
        } else if (saved != null && order.getStatus() != FoodOrder.Status.PLACED) {
            if (freeDeadline != null && !now.isAfter(freeDeadline)) {
                reason = "Free cancellation is available within " + saved.freeWindowMinutes() + " minutes after chef acceptance.";
            } else {
                percent = saved.afterWindowPercent();
                reason = "The free cancellation window has ended.";
            }
        }
        long gross = Math.multiplyExact((long) order.getUnitPricePaise(), order.getQuantity());
        long fee = (gross * percent + 50L) / 100L;
        long refundable = order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID ? gross - fee : 0L;
        boolean providerMinimumMet = order.getPaymentMethod() != FoodOrder.PaymentMethod.RAZORPAY
                || order.getPaymentStatus() != FoodOrder.PaymentStatus.PAID || refundable == 0 || refundable >= 100;
        if (!providerMinimumMet) reason += " The eligible Razorpay refund is below the provider's INR 1.00 minimum.";
        return new Quote(providerMinimumMet, fee, refundable, percent, reason, freeDeadline, saved == null ? null : saved.version());
    }

    public record Snapshot(String version, Integer freeWindowMinutes, Integer afterWindowPercent, Integer readyPercent) {}
    public record Quote(boolean cancellable, long chargePaise, long refundablePaise, int chargePercent,
                        String reason, Instant freeCancellationDeadline, String policyVersion) {
        private static Quote unavailable(String reason) {
            return new Quote(false, 0, 0, 0, reason, null, null);
        }
    }
}
