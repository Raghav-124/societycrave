package com.oursociety.payment;

import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import com.oursociety.interaction.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;
import java.util.regex.Pattern;

/** Persists refund intent before calling Razorpay, allowing retries to reuse one amount and idempotency key. */
@Service
public class RefundService {
    private static final List<RefundRecord.Status> RESERVED = List.of(
        RefundRecord.Status.REQUESTED, RefundRecord.Status.PENDING,
        RefundRecord.Status.SUBMISSION_UNKNOWN, RefundRecord.Status.PROCESSED);
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9_-]{10,64}");

    private final RefundRecordRepository refunds;
    private final PaymentRepository payments;
    private final FoodOrderRepository orders;
    private final PaymentGateway gateway;
    private final TransactionOperations transactions;
    private final NotificationService notifications;

    @Autowired
    public RefundService(RefundRecordRepository refunds, PaymentRepository payments, FoodOrderRepository orders,
                        PaymentGateway gateway, PlatformTransactionManager transactionManager,
                        NotificationService notifications) {
        this(refunds, payments, orders, gateway, transactionTemplate(transactionManager), notifications);
    }

    public RefundService(RefundRecordRepository refunds, PaymentRepository payments, FoodOrderRepository orders,
                        PaymentGateway gateway, PlatformTransactionManager transactionManager) {
        this(refunds, payments, orders, gateway, transactionTemplate(transactionManager), null);
    }

    /** A transaction-free constructor keeps the domain tests focused on state rules. */
    public RefundService(RefundRecordRepository refunds, PaymentRepository payments,
                        FoodOrderRepository orders, PaymentGateway gateway) {
        this(refunds, payments, orders, gateway, (TransactionOperations) null, null);
    }

    private RefundService(RefundRecordRepository refunds, PaymentRepository payments, FoodOrderRepository orders,
                          PaymentGateway gateway, TransactionOperations transactions, NotificationService notifications) {
        this.refunds = refunds;
        this.payments = payments;
        this.orders = orders;
        this.gateway = gateway;
        this.transactions = transactions;
        this.notifications = notifications;
    }

    /**
     * An order cancellation commits inventory and order state first. The refund intent is
     * created after that commit, then submitted with its durable key outside the DB transaction.
     */
    public RefundRecord refundForCancelledOrder(UUID actor, FoodOrder order, String reason) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            UUID orderId = order.getId();
            String cleanReason = reason == null ? "Order cancelled" : reason.trim();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        requestCancellationRefund(actor, orderId, cleanReason);
                    } catch (RuntimeException ignored) {
                        // The cancelled order stays committed; admin recovery can inspect its payment record.
                    }
                }
            });
            return null;
        }
        return requestCancellationRefund(actor, order.getId(), reason);
    }

    private RefundRecord requestCancellationRefund(UUID actor, UUID orderId, String reason) {
        return requestCancellationRefund(actor, orderId, null, reason, "sc-refund-" + orderId);
    }

    /** Schedules one durable partial cancellation refund after the order transaction commits. */
    public RefundRecord refundForCancellation(UUID actor, UUID orderId, long amountPaise, String reason) {
        String key = "sc-cancel-" + orderId;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    try { requestCancellationRefund(actor, orderId, amountPaise, reason, key); }
                    catch (RuntimeException ignored) { /* The durable cancellation remains available for refund reconciliation. */ }
                }
            });
            return null;
        }
        return requestCancellationRefund(actor, orderId, amountPaise, reason, key);
    }

    private RefundRecord requestCancellationRefund(UUID actor, UUID orderId, Long requestedAmount,
                                                    String reason, String idempotencyKey) {
        Prepared prepared = inTransaction(status -> {
            FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
            Payment payment = payments.findByOrderIdForUpdate(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Payment record not found"));
            requireRefundable(order, payment);

            RefundRecord prior = refunds.findByKeyForUpdate(idempotencyKey).orElse(null);
            if (prior != null) {
                if (requestedAmount != null && prior.getAmountPaise() != requestedAmount) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cancellation refund key was already used for a different amount");
                }
                if (canRetry(prior)) return new Prepared(prior.getId(), payment.getProviderPaymentId(), true);
                return new Prepared(prior.getId(), payment.getProviderPaymentId(), false);
            }

            long amount = requestedAmount == null ? payment.getAmountPaise() : requestedAmount;
            long already = refunds.sumReservedForOrder(orderId, RESERVED);
            if (amount < 100 || amount > payment.getAmountPaise() || already + amount > payment.getAmountPaise()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Refund is below the provider minimum or exceeds the remaining captured amount");
            }
            RefundRecord intent = refunds.saveAndFlush(new RefundRecord(payment, orderId, actor, amount,
                normalizeReason(reason), idempotencyKey));
            return new Prepared(intent.getId(), payment.getProviderPaymentId(), true);
        });
        return prepared.submit ? submit(prepared.refundId, prepared.providerPaymentId) : load(prepared.refundId);
    }

    public RefundRecord requestAdminRefund(UUID admin, UUID orderId, long amount, String reason, String idempotencyKey) {
        Prepared prepared = inTransaction(status -> {
            FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
            if (order.getStatus() != FoodOrder.Status.CANCELLED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancel the order before requesting its refund");
            }
            Payment payment = payments.findByOrderIdForUpdate(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Payment record not found"));
            requireRefundable(order, payment);
            if (amount < 100 || amount > payment.getAmountPaise()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Refund must be at least INR 1 and cannot exceed the captured amount");
            }
            if (idempotencyKey == null || !IDEMPOTENCY_KEY.matcher(idempotencyKey).matches()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Refund idempotency key is invalid");
            }
            if (reason == null || reason.isBlank() || reason.trim().length() > 512) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Refund reason is required");
            }

            RefundRecord prior = refunds.findByKeyForUpdate(idempotencyKey).orElse(null);
            if (prior != null) {
                if (!prior.getOrderId().equals(orderId) || prior.getAmountPaise() != amount) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key was used for another refund");
                }
                return new Prepared(prior.getId(), payment.getProviderPaymentId(), canRetry(prior));
            }
            long reserved = refunds.sumReservedForOrder(orderId, RESERVED);
            if (reserved + amount > payment.getAmountPaise()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Refund exceeds remaining captured amount");
            }
            RefundRecord intent = refunds.saveAndFlush(new RefundRecord(payment, orderId, admin, amount,
                reason.trim(), idempotencyKey));
            return new Prepared(intent.getId(), payment.getProviderPaymentId(), true);
        });
        return prepared.submit ? submit(prepared.refundId, prepared.providerPaymentId) : load(prepared.refundId);
    }

    /** Defers an admin refund until its enclosing order/audit transaction releases its row locks. */
    public void requestAdminRefundAfterCommit(UUID admin, UUID orderId, long amount, String reason, String idempotencyKey) {
        if (amount == 0) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            requestAdminRefund(admin, orderId, amount, reason, idempotencyKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { requestAdminRefund(admin, orderId, amount, reason, idempotencyKey); }
                catch (RuntimeException ignored) { /* Admin refund history/reconciliation remains the recovery path. */ }
            }
        });
    }

    /** Returns captured paise not already refunded or held by an unfinished refund request. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public long remainingCapturedPaise(UUID orderId) {
        Payment payment = payments.findByOrderId(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Payment record not found"));
        long alreadyReserved = refunds.sumReservedForOrder(orderId, RESERVED);
        return Math.max(0L, payment.getAmountPaise() - alreadyReserved);
    }

    /** Retry uses the stored amount and exact provider key; callers cannot create a fresh duplicate. */
    public RefundRecord retryAdminRefund(UUID refundId) {
        Prepared prepared = inTransaction(status -> {
            RefundRecord record = refunds.findByIdForUpdate(refundId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Refund record not found"));
            if (!canRetry(record)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Refund is not awaiting provider reconciliation");
            }
            return new Prepared(record.getId(), record.getPayment().getProviderPaymentId(), true);
        });
        return submit(prepared.refundId, prepared.providerPaymentId);
    }

    // Provider calls run between short database transactions; holding row locks across network I/O
    // would block order updates, while persisting first makes interrupted submissions recoverable.
    private RefundRecord submit(UUID refundId, String providerPaymentId) {
        String providerRefundId = null;
        RefundRecord.Status outcome = RefundRecord.Status.SUBMISSION_UNKNOWN;
        try {
            RefundRecord record = load(refundId);
            PaymentGateway.RefundResponse response = gateway.requestRefund(
                providerPaymentId, record.getAmountPaise(), record.getIdempotencyKey());
            if (response != null && response.providerRefundId() != null
                && response.amountPaise() == record.getAmountPaise() && "INR".equals(response.currency())) {
                providerRefundId = response.providerRefundId();
                outcome = mapStatus(response.status());
            }
        } catch (RuntimeException providerUnavailable) {
            // Keep the durable intent and reuse its key if a later retry is needed.
        }
        String confirmedRefundId = providerRefundId;
        RefundRecord.Status confirmedStatus = outcome;
        return inTransaction(status -> {
            RefundRecord current = refunds.findByIdForUpdate(refundId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Refund record not found"));
            current.applyProviderResult(confirmedRefundId, confirmedStatus);
            RefundRecord saved = refunds.save(current);
            notifyStatus(saved);
            return saved;
        });
    }

    private RefundRecord load(UUID id) {
        return inTransaction(status -> refunds.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Refund record not found")));
    }

    private static boolean canRetry(RefundRecord record) {
        return record.getStatus() == RefundRecord.Status.REQUESTED
            || record.getStatus() == RefundRecord.Status.SUBMISSION_UNKNOWN;
    }

    private static void requireRefundable(FoodOrder order, Payment payment) {
        if (order.getStatus() != FoodOrder.Status.CANCELLED || payment.getProvider() != Payment.Provider.RAZORPAY
            || payment.getStatus() != Payment.Status.CAPTURED || payment.getProviderPaymentId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Only captured Razorpay payments on cancelled orders are refundable");
        }
    }

    private static String normalizeReason(String reason) {
        return reason == null || reason.isBlank() ? "Order cancelled" : reason.trim();
    }

    private <T> T inTransaction(TransactionCallback<T> callback) {
        return transactions == null ? callback.doInTransaction(new SimpleTransactionStatus()) : transactions.execute(callback);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<RefundRecord> forOrder(UUID orderId) {
        return refunds.findAllByOrderIdOrderByCreatedAtAsc(orderId);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Page<RefundRecord> pageForAdmin(RefundRecord.Status status, String pattern, Pageable pageable) {
        return refunds.findAllForAdmin(status, pattern, pageable);
    }

    public void reconcileWebhook(String providerRefundId, String paymentId, long amount, String status) {
        inTransaction(transactionStatus -> {
            RefundRecord record = refunds.findByProviderRefundIdForUpdate(providerRefundId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Refund record not found"));
            if (!record.getPayment().getProviderPaymentId().equals(paymentId) || record.getAmountPaise() != amount) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Refund webhook does not match the request");
            }
            record.applyProviderResult(providerRefundId, mapStatus(status));
            notifyStatus(record);
            return null;
        });
    }

    private static RefundRecord.Status mapStatus(String status) {
        return switch (status == null ? "" : status.toLowerCase()) {
            case "processed" -> RefundRecord.Status.PROCESSED;
            case "failed", "rejected" -> RefundRecord.Status.FAILED;
            case "pending" -> RefundRecord.Status.PENDING;
            default -> RefundRecord.Status.SUBMISSION_UNKNOWN;
        };
    }

    private static TransactionOperations transactionTemplate(PlatformTransactionManager manager) {
        TransactionTemplate template = new TransactionTemplate(manager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private void notifyStatus(RefundRecord refund) {
        if (notifications == null) return;
        orders.findById(refund.getOrderId()).ifPresent(order -> notifications.create(order.getResidentUserId(),
            "refund:" + refund.getId() + ":" + refund.getStatus().name(), "REFUND_STATUS", "Refund update",
            "Your refund is " + refund.getStatus().name().toLowerCase().replace('_', ' ') + ".",
            "ORDER", refund.getOrderId()));
    }

    private record Prepared(UUID refundId, String providerPaymentId, boolean submit) {}
}
