package com.oursociety.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.util.UUID;
import java.util.HexFormat;
import com.oursociety.interaction.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;

/** Reconciles local order payment state only after server-side provider evidence has been checked. */
@Service
public class PaymentService {
    private static final String RAZORPAY = "RAZORPAY";
    private final PaymentRepository payments;
    private final WebhookEventRepository webhookEvents;
    private final FoodOrderRepository orders;
    private final ListingRepository listings;
    private final PaymentGateway gateway;
    private final ObjectMapper objectMapper;
    private final RefundService refunds;
    private final NotificationService notifications;

    @Autowired
    public PaymentService(PaymentRepository payments, WebhookEventRepository webhookEvents,
                          FoodOrderRepository orders, ListingRepository listings,
                          PaymentGateway gateway, ObjectMapper objectMapper, RefundService refunds,
                          NotificationService notifications) {
        this.payments = payments;
        this.webhookEvents = webhookEvents;
        this.orders = orders;
        this.listings = listings;
        this.gateway = gateway;
        this.objectMapper = objectMapper;
        this.refunds = refunds;
        this.notifications = notifications;
    }

    public PaymentService(PaymentRepository payments,WebhookEventRepository webhookEvents,FoodOrderRepository orders,
                          ListingRepository listings,PaymentGateway gateway,ObjectMapper objectMapper,RefundService refunds){
        this(payments,webhookEvents,orders,listings,gateway,objectMapper,refunds,null);
    }

    @Transactional
    public Payment initialize(FoodOrder order) {
        int amount = Math.multiplyExact(order.getQuantity(), order.getUnitPricePaise());
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.CASH_ON_PICKUP) {
            return payments.save(new Payment(order, Payment.Provider.CASH, null, amount, Payment.Status.CREATED));
        }
        String providerOrderId = gateway.createOrder(order.getId(), amount);
        return payments.save(new Payment(order, Payment.Provider.RAZORPAY, providerOrderId, amount, Payment.Status.CREATED));
    }

    @Transactional
    public Payment createRazorpayOrder(UUID userId, UUID orderId) {
        FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.getResidentUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (order.getStatus() == FoodOrder.Status.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancelled orders cannot be paid");
        }
        if (order.getPaymentMethod() != FoodOrder.PaymentMethod.RAZORPAY) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is configured for cash on pickup");
        }
        Payment existing = payments.findByOrderId(orderId).orElse(null);
        if (existing != null) {
            if (existing.getStatus() == Payment.Status.CANCELLED || existing.getStatus() == Payment.Status.FAILED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment cannot be retried");
            }
            return existing;
        }
        int amount = Math.multiplyExact(order.getQuantity(), order.getUnitPricePaise());
        String providerOrderId = gateway.createOrder(order.getId(), amount);
        return payments.save(new Payment(order, Payment.Provider.RAZORPAY, providerOrderId, amount, Payment.Status.CREATED));
    }

    @Transactional
    public Payment verify(UUID userId, UUID orderId, String providerOrderId, String providerPaymentId, String signature) {
        FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.getResidentUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (order.getStatus() == FoodOrder.Status.CANCELLED
            || order.getPaymentStatus() == FoodOrder.PaymentStatus.FAILED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancelled orders cannot be paid");
        }
        Payment payment = payments.findByOrderId(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.CONFLICT, "Payment record not found"));
        if (payment.getProvider() != Payment.Provider.RAZORPAY
            || providerOrderId == null || !providerOrderId.equals(payment.getProviderOrderId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment order does not match");
        }
        if (payment.getStatus() == Payment.Status.CANCELLED || payment.getStatus() == Payment.Status.FAILED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment is no longer payable");
        }
        if (payment.getStatus() == Payment.Status.CAPTURED
            && !providerPaymentId.equals(payment.getProviderPaymentId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A different payment has already been captured for this order");
        }
        // Checkout callbacks are user-controlled input. The signature binds the provider order and
        // payment ids; the following provider lookup independently confirms amount, currency and capture.
        if (!gateway.verifyPaymentSignature(providerOrderId, providerPaymentId, signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment signature verification failed");
        }
        PaymentGateway.ProviderPayment providerPayment = gateway.fetchPayment(providerPaymentId);
        if (providerPayment == null
            || !providerPaymentId.equals(providerPayment.providerPaymentId())
            || !providerOrderId.equals(providerPayment.providerOrderId())
            || providerPayment.amountPaise() != payment.getAmountPaise()
            || providerPayment.amountPaise() != expectedAmountPaise(order)
            || !"INR".equals(providerPayment.currency())
            || !"captured".equalsIgnoreCase(providerPayment.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Razorpay payment details do not match this order");
        }
        payment.capture(providerPaymentId, true);
        if (payment.getStatus() == Payment.Status.CAPTURED) {
            order.markPaid();
            notifyPayment(order,"PAYMENT_CONFIRMED","Payment confirmed","Your online payment has been confirmed.");
        }
        return payment;
    }

    @Transactional
    public void reconcileWebhook(String eventId, String signature, byte[] payload) {
        // Verify the exact raw request body before parsing or claiming its event id.
        if (!gateway.verifyWebhookSignature(payload, signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook signature verification failed");
        }
        String stableEventId = eventId == null || eventId.isBlank() ? digest(payload) : eventId.trim();
        if (stableEventId.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook event id is too long");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (java.io.IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay webhook payload");
        }
        String event = root.path("event").asText("");
        if (event.equals("refund.processed") || event.equals("refund.failed")) {
            JsonNode refund = root.path("payload").path("refund").path("entity");
            String refundId=refund.path("id").asText("");
            String paymentId=refund.path("payment_id").asText("");
            long refundAmount=refund.path("amount").asLong(-1);
            String refundStatus=refund.path("status").asText("");
            if(refundId.isBlank()||paymentId.isBlank()||refundAmount<1||refundStatus.isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Razorpay refund webhook details are invalid");
            if(!claimWebhookEvent(stableEventId)) return;
            refunds.reconcileWebhook(refundId,paymentId,refundAmount,refundStatus);
            return;
        }
        if (!event.equals("payment.captured") && !event.equals("payment.authorized") && !event.equals("payment.failed")) {
            claimWebhookEvent(stableEventId);
            return;
        }
        JsonNode entity = root.path("payload").path("payment").path("entity");
        String providerOrderId = entity.path("order_id").asText("");
        String providerPaymentId = entity.path("id").asText("");
        String providerStatus = entity.path("status").asText("");
        String currency = entity.path("currency").asText("");
        JsonNode amount = entity.path("amount");
        int amountPaise = amount.isIntegralNumber() && amount.canConvertToInt() ? amount.intValue() : -1;
        if (providerOrderId.isBlank() || providerPaymentId.isBlank() || amountPaise < 0
            || !"INR".equals(currency) || !eventStatusMatches(event, providerStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Razorpay webhook payment details are invalid");
        }
        if (!claimWebhookEvent(stableEventId)) return;
        Payment paymentCandidate = payments.findByProviderOrderId(providerOrderId).orElse(null);
        if (paymentCandidate == null) return;
        FoodOrder order = orders.findByIdForUpdate(paymentCandidate.getOrder().getId()).orElse(null);
        if (order == null) return;
        Payment payment = payments.findByProviderOrderIdForUpdate(providerOrderId).orElse(null);
        if (payment == null || payment.getProvider() != Payment.Provider.RAZORPAY) return;
        if (!providerOrderId.equals(payment.getProviderOrderId())
            || !order.getId().equals(payment.getOrder().getId())
            || amountPaise != payment.getAmountPaise()
            || amountPaise != expectedAmountPaise(order)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Razorpay webhook does not match the payment");
        }
        if (!payment.canReceiveProviderUpdate() || order.getStatus() == FoodOrder.Status.CANCELLED) return;
        switch (event) {
            case "payment.captured" -> {
                payment.capture(providerPaymentId, true);
                order.markPaid();
                notifyPayment(order,"PAYMENT_CONFIRMED","Payment confirmed","Your online payment has been confirmed.");
            }
            case "payment.authorized" -> payment.authorize(providerPaymentId);
            case "payment.failed" -> {
                payment.fail(providerPaymentId);
                order.markPaymentFailed();
                restoreAndCancel(order);
                notifyPayment(order,"PAYMENT_FAILED","Payment failed","The online payment could not be confirmed.");
            }
            default -> throw new IllegalStateException("Unsupported payment event");
        }
    }

    @Transactional
    public void collectCash(FoodOrder order) {
        if (order.getPaymentMethod() != FoodOrder.PaymentMethod.CASH_ON_PICKUP) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only cash-on-pickup orders can be collected here");
        }
        Payment payment = payments.findByOrderId(order.getId()).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.CONFLICT, "Payment record not found"));
        if (payment.getStatus() != Payment.Status.COLLECTED) {
            if (payment.getStatus() != Payment.Status.CREATED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cash payment cannot be collected in its current state");
            }
            payment.collectCash();
            order.markCashCollected();
        }
    }

    @Transactional
    public void expirePendingPayment(UUID orderId, java.time.Instant cutoff) {
        FoodOrder order = orders.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getCreatedAt().isAfter(cutoff)
            || order.getPaymentMethod() != FoodOrder.PaymentMethod.RAZORPAY
            || order.getPaymentStatus() != FoodOrder.PaymentStatus.PENDING
            || order.getStatus() != FoodOrder.Status.PLACED) {
            return;
        }
        Payment payment = payments.findByOrderIdForUpdate(orderId).orElse(null);
        if (payment == null || !payment.canReceiveProviderUpdate()
            || payment.getProvider() != Payment.Provider.RAZORPAY) {
            return;
        }
        final java.util.List<PaymentGateway.ProviderPayment> providerPayments;
        try {
            providerPayments = gateway.fetchPaymentsForOrder(payment.getProviderOrderId());
        } catch (RuntimeException providerUnavailable) {
            // Never release reserved stock while the provider's payment state cannot be checked.
            return;
        }
        if (providerPayments == null) return;
        for (PaymentGateway.ProviderPayment providerPayment : providerPayments) {
            if (!payment.getProviderOrderId().equals(providerPayment.providerOrderId())
                || providerPayment.providerPaymentId() == null
                || providerPayment.amountPaise() != payment.getAmountPaise()
                || providerPayment.amountPaise() != expectedAmountPaise(order)
                || !"INR".equals(providerPayment.currency())) {
                return;
            }
            String status = providerPayment.status() == null ? "" : providerPayment.status().toLowerCase();
            if ("captured".equals(status)) {
                payment.capture(providerPayment.providerPaymentId(), false);
                order.markPaid();
                notifyPayment(order,"PAYMENT_CONFIRMED","Payment confirmed","Your online payment has been confirmed.");
                return;
            }
            // An authorization or unknown provider state can still become a charge; keep stock reserved.
            if (!"failed".equals(status) && !"cancelled".equals(status)) return;
        }
        payment.cancel();
        order.markPaymentFailed();
        restoreAndCancel(order);
        notifyPayment(order,"PAYMENT_FAILED","Payment expired","The online payment expired and inventory was released.");
    }

    public String publicKeyId() {
        return gateway.publicKeyId();
    }

    private boolean claimWebhookEvent(String eventId) {
        int inserted = webhookEvents.claimEvent(UUID.randomUUID().toString(), RAZORPAY, eventId, java.time.Instant.now());
        return inserted > 0;
    }

    private void restoreAndCancel(FoodOrder order) {
        if (order.getStatus() == FoodOrder.Status.CANCELLED) return;
        Listing listing = listings.findByIdForUpdate(order.getListing().getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Listing for payment no longer exists"));
        try {
            listing.releaseReserved(order.getQuantity());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment inventory reservation is invalid");
        }
        order.cancel(null, "Razorpay payment failed or expired");
    }

    private static boolean eventStatusMatches(String event, String status) {
        return switch (event) {
            case "payment.captured" -> "captured".equalsIgnoreCase(status);
            case "payment.authorized" -> "authorized".equalsIgnoreCase(status);
            case "payment.failed" -> "failed".equalsIgnoreCase(status);
            default -> false;
        };
    }

    private static long expectedAmountPaise(FoodOrder order) {
        return (long) order.getQuantity() * order.getUnitPricePaise();
    }

    private void notifyPayment(FoodOrder order,String type,String title,String message){
        if(notifications!=null) notifications.create(order.getResidentUserId(),"payment:"+order.getId()+":"+type,
            type,title,message,"ORDER",order.getId());
    }

    private static String digest(byte[] payload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
