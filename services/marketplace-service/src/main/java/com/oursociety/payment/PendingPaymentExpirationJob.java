package com.oursociety.payment;

import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** Reconciles a bounded batch of old payment attempts so one provider outage cannot release stock. */
@Component
public class PendingPaymentExpirationJob {
    private static final int BATCH_SIZE = 100;

    private final FoodOrderRepository orders;
    private final PaymentService payments;
    private final Duration pendingPaymentTimeout;

    public PendingPaymentExpirationJob(
        FoodOrderRepository orders,
        PaymentService payments,
        @Value("${app.payment.pending-timeout:PT30M}") Duration pendingPaymentTimeout
    ) {
        if (pendingPaymentTimeout.isNegative() || pendingPaymentTimeout.isZero()) {
            throw new IllegalArgumentException("Pending payment timeout must be positive");
        }
        this.orders = orders;
        this.payments = payments;
        this.pendingPaymentTimeout = pendingPaymentTimeout;
    }

    @Scheduled(fixedDelayString = "${app.payment.expiry-scan-interval-ms:60000}")
    public void expireAbandonedPayments() {
        Instant cutoff = Instant.now().minus(pendingPaymentTimeout);
        orders.findExpiredRazorpayOrderIds(
                FoodOrder.PaymentMethod.RAZORPAY,
                FoodOrder.PaymentStatus.PENDING,
                FoodOrder.Status.PLACED,
                cutoff,
                PageRequest.of(0, BATCH_SIZE))
            .forEach(orderId -> payments.expirePendingPayment(orderId, cutoff));
    }
}
