package com.oursociety.order;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import com.oursociety.payment.PaymentService;
import com.oursociety.payment.RefundService;
import com.oursociety.interaction.NotificationService;
import com.oursociety.customization.CustomizationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.Instant;
import com.oursociety.payment.RefundRecord;

/** Owns order transitions and coordinates Identity membership, inventory locks and payment state. */
@Service
public class FoodOrderService {
    private final FoodOrderRepository orders;
    private final ListingRepository listings;
    private final ChefService chefs;
    private final IdentityClient identity;
    private final PaymentService payments;
    private final RefundService refunds;
    private final CustomizationService customizations;
    private final NotificationService notifications;
    private final CancellationPolicy cancellationPolicy;
    private final CashCancellationAssessmentRepository cashAssessments;

    @Autowired
    public FoodOrderService(FoodOrderRepository orders, ListingRepository listings, ChefService chefs,
                            IdentityClient identity, PaymentService payments, RefundService refunds,
                            CustomizationService customizations, NotificationService notifications,
                            CancellationPolicy cancellationPolicy, CashCancellationAssessmentRepository cashAssessments) {
        this.orders = orders;
        this.listings = listings;
        this.chefs = chefs;
        this.identity = identity;
        this.payments = payments;
        this.refunds = refunds;
        this.customizations = customizations;
        this.notifications = notifications;
        this.cancellationPolicy = cancellationPolicy;
        this.cashAssessments = cashAssessments;
    }

    public FoodOrderService(FoodOrderRepository orders, ListingRepository listings, ChefService chefs,
                            IdentityClient identity, PaymentService payments, RefundService refunds) {
        this(orders,listings,chefs,identity,payments,refunds,null,null,null,null);
    }

    @Transactional
    public FoodOrder place(UUID userId, UUID listingId, int quantity, UUID societyId,
                           FoodOrder.PaymentMethod requestedPaymentMethod) {
        return place(userId, listingId, quantity, societyId, requestedPaymentMethod, List.of(), null);
    }

    @Transactional
    public FoodOrder place(UUID userId, UUID listingId, int quantity, UUID societyId,
                           FoodOrder.PaymentMethod requestedPaymentMethod, List<UUID> selectedOptions,
                           String specialInstructions) {
        return place(userId, listingId, quantity, societyId, requestedPaymentMethod, selectedOptions, specialInstructions, false);
    }

    @Transactional
    public FoodOrder place(UUID userId, UUID listingId, int quantity, UUID societyId,
                           FoodOrder.PaymentMethod requestedPaymentMethod, List<UUID> selectedOptions,
                           String specialInstructions, boolean cancellationPolicyAcknowledged) {
        if (quantity < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be positive");
        if (societyId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "societyId is required");
        if (!cancellationPolicyAcknowledged) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "The cancellation policy must be reviewed before placing a new order");
        IdentityClient.ActiveMembership membership = identity.requireActiveMembership(userId, societyId);
        Listing listing = listings.findByIdForUpdate(listingId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
        if (listing.getStatus() != Listing.Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not active");
        }
        if (!societyId.equals(listing.getSocietyId()) || !listing.getChef().getSocietyId().equals(societyId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Listing is outside your society");
        }
        if (listing.getChef().getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chefs cannot order their own listings");
        }
        CustomizationService.Quote quote = customizations == null
            ? new CustomizationService.Quote(listing.getPricePaise(), "[]", null)
            : customizations.quote(userId, listing, selectedOptions, specialInstructions);
        if ((long) quote.unitPricePaise() * quantity > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order total exceeds the supported maximum");
        }
        // The listing is pessimistically locked before reservation, so concurrent orders cannot
        // both consume the same available portions.
        try {
            listing.reserve(quantity);
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient available portions");
        }
        FoodOrder.PaymentMethod paymentMethod = requestedPaymentMethod == null
            ? FoodOrder.PaymentMethod.CASH_ON_PICKUP : requestedPaymentMethod;
        FoodOrder order = new FoodOrder(userId, listing, quantity, membership.unitNumber(), paymentMethod,
            quote.unitPricePaise(), quote.snapshot(), quote.specialInstructions());
        if (cancellationPolicy != null) order.applyCancellationPolicy(cancellationPolicy.snapshot());
        order.acknowledgeCancellationPolicy(Instant.now());
        order = orders.saveAndFlush(order);
        payments.initialize(order);
        if (notifications != null) notifications.create(listing.getChef().getUserId(), "order:placed:chef:" + order.getId(),
            "ORDER_PLACED", "New order", "A resident placed an order for " + order.getListingTitleSnapshot(), "ORDER", order.getId());
        return order;
    }

    @Transactional(readOnly = true)
    public List<FoodOrder> mine(UUID userId) {
        return orders.findAllByResidentUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public FoodOrder getForUser(UUID userId, UUID orderId) {
        FoodOrder order = orders.findDetailedById(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getResidentUserId().equals(userId)) return order;
        Chef chef = chefs.requireOwnedActiveChef(userId);
        if (!order.getChef().getId().equals(chef.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public List<FoodOrder> received(UUID userId) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        return orders.findAllByChefOrderByCreatedAtDesc(chef);
    }

    /** Saves authoritative stage timestamps under the same order lock used by cancellation quotes. */
    @Transactional
    public FoodOrder updateStatus(UUID userId, UUID orderId, FoodOrder.Status next) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        FoodOrder order = lockOrder(orderId);
        requireChefOwnership(chef, order);
        if (next == null || !validTransition(order.getStatus(), next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid order status transition");
        }
        if (next == FoodOrder.Status.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use the chef cancellation action with a reason");
        }
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.RAZORPAY
            && order.getPaymentStatus() != FoodOrder.PaymentStatus.PAID) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Online payment must be verified before order preparation");
        }
        if (next == FoodOrder.Status.FULFILLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup must be verified with the resident's one-time code");
        order.transitionTo(next);
        if (notifications != null) notifications.create(order.getResidentUserId(), "order:status:" + orderId + ":" + next.name(),
            next == FoodOrder.Status.READY_FOR_PICKUP ? "ORDER_READY" : "ORDER_STATUS", "Order update",
            "Your order is now " + next.name().toLowerCase().replace('_', ' ') + ".", "ORDER", orderId);
        return order;
    }

    /** Quotes the caller's order using its saved policy snapshot and current locked lifecycle state. */
    @Transactional(readOnly = true)
    public CancellationPolicy.Quote previewCancellation(UUID userId, UUID orderId) {
        FoodOrder order = orders.findDetailedById(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.getResidentUserId().equals(userId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        return cancellationPolicy.quote(order, Instant.now());
    }

    /** Confirms a fresh quote under the order lock so a simultaneous chef transition cannot change the fee. */
    @Transactional
    public FoodOrder cancelByResident(UUID userId, UUID orderId, Long quotedChargePaise, Instant quotedUpdatedAt) {
        FoodOrder order = lockOrder(orderId);
        if (!order.getResidentUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        CancellationPolicy.Quote quote = cancellationPolicy.quote(order, Instant.now());
        if (!quote.cancellable()) throw new ResponseStatusException(HttpStatus.CONFLICT, quote.reason());
        boolean policyOrder = order.getCancellationPolicyVersion() != null;
        if (policyOrder && (quotedChargePaise == null || quotedUpdatedAt == null))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review the latest cancellation quote before confirming");
        if (quotedChargePaise != null && quotedChargePaise != quote.chargePaise()
                || quotedUpdatedAt != null && !quotedUpdatedAt.equals(order.getUpdatedAt()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The order changed. Review the updated cancellation quote.");
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.RAZORPAY
            && order.getPaymentStatus() == FoodOrder.PaymentStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Online payment is still pending reconciliation");
        }
        if (order.getPaymentStatus() == FoodOrder.PaymentStatus.COLLECTED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Collected orders cannot be cancelled");
        cancelAndRestore(order, userId, "Resident requested cancellation", quote.chargePaise(), quote.refundablePaise());
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.CASH_ON_PICKUP && quote.chargePaise() > 0 && cashAssessments != null)
            cashAssessments.save(new CashCancellationAssessment(order, quote.chargePaise(), quote.policyVersion(), quote.reason()));
        if (order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID && quote.refundablePaise() > 0)
            refunds.refundForCancellation(userId, order.getId(), quote.refundablePaise(), "Resident cancellation: " + quote.reason());
        if (notifications != null) notifications.create(order.getChef().getUserId(), "order:cancelled:chef:" + orderId,
            "ORDER_CANCELLED", "Order cancelled", "A resident cancelled an order.", "ORDER", orderId);
        return order;
    }

    /** Compatibility for internal callers that cancel only legacy/no-fee orders. */
    @Transactional
    public FoodOrder cancelByResident(UUID userId, UUID orderId) {
        FoodOrder order = lockOrder(orderId);
        if (order.getCancellationPolicyVersion() != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review the latest cancellation quote before confirming");
        CancellationPolicy.Quote quote = cancellationPolicy.quote(order, Instant.now());
        return cancelByResident(userId, orderId, quote.chargePaise(), order.getUpdatedAt());
    }

    /** Chef-initiated cancellation carries no customer fee and requests a full refund for captured payment. */
    @Transactional
    public FoodOrder cancelByChef(UUID userId, UUID orderId, String reason) {
        Chef chef=chefs.requireOwnedActiveChef(userId);
        FoodOrder order=lockOrder(orderId);
        requireChefOwnership(chef,order);
        if(reason==null||reason.isBlank()||reason.trim().length()>512) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cancellation reason is required");
        if(!List.of(FoodOrder.Status.PLACED,FoodOrder.Status.ACCEPTED,FoodOrder.Status.PREPARING,FoodOrder.Status.READY_FOR_PICKUP).contains(order.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This order can no longer be cancelled");
        if(order.getPaymentStatus()==FoodOrder.PaymentStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT,"Online payment is pending reconciliation");
        if(order.getPaymentStatus()==FoodOrder.PaymentStatus.COLLECTED) throw new ResponseStatusException(HttpStatus.CONFLICT,"Collected cash orders cannot be cancelled automatically");
        long fullRefund = order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID
            ? (long) order.getUnitPricePaise() * order.getQuantity() : 0L;
        cancelAndRestore(order,userId,reason.trim(),0L,fullRefund);
        if(order.getPaymentStatus()==FoodOrder.PaymentStatus.PAID) refunds.refundForCancelledOrder(userId,order,reason.trim());
        if (notifications != null) notifications.create(order.getResidentUserId(), "order:cancelled:resident:" + orderId,
            "ORDER_CANCELLED", "Order cancelled", "The chef cancelled your order.", "ORDER", orderId);
        return order;
    }

    @Transactional
    public FoodOrder collectCash(UUID userId, UUID orderId) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        FoodOrder order = lockOrder(orderId);
        requireChefOwnership(chef, order);
        if (order.getStatus() != FoodOrder.Status.READY_FOR_PICKUP) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cash can be collected at pickup");
        }
        payments.collectCash(order);
        return order;
    }

    /** Restores only unprepared stock; prepared or ready portions stay reserved so cancellation cannot relist them. */
    private void cancelAndRestore(FoodOrder order, UUID actor, String reason, long chargePaise, long refundPaise) {
        if (order.getPaymentStatus() == FoodOrder.PaymentStatus.COLLECTED
            || (order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID && order.getPaymentMethod() != FoodOrder.PaymentMethod.RAZORPAY)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Paid orders require manual refund handling");
        }
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.RAZORPAY
            && order.getPaymentStatus() == FoodOrder.PaymentStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Online payment is still pending reconciliation");
        }
        // Once preparation starts the food is not silently returned to saleable inventory.
        if (order.getStatus() == FoodOrder.Status.PLACED || order.getStatus() == FoodOrder.Status.ACCEPTED) {
            Listing listing = listings.findByIdForUpdate(order.getListing().getId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Order listing no longer exists"));
            try {
                listing.releaseReserved(order.getQuantity());
            } catch (IllegalStateException exception) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Order inventory reservation is invalid");
            }
        }
        order.cancel(actor, reason, chargePaise, refundPaise);
        if (order.getPaymentStatus() == FoodOrder.PaymentStatus.PENDING) order.markPaymentFailed();
        if (order.getPayment() != null
            && (order.getPayment().getStatus() == com.oursociety.payment.Payment.Status.CREATED
                || order.getPayment().getStatus() == com.oursociety.payment.Payment.Status.AUTHORIZED)) {
            order.getPayment().cancel();
        }
    }

    private FoodOrder lockOrder(UUID orderId) {
        return orders.findByIdForUpdate(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    private static void requireChefOwnership(Chef chef, FoodOrder order) {
        if (!order.getChef().getId().equals(chef.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
    }

    private static boolean validTransition(FoodOrder.Status current, FoodOrder.Status next) {
        return switch (current) {
            case PLACED -> next == FoodOrder.Status.ACCEPTED || next == FoodOrder.Status.CANCELLED;
            case ACCEPTED -> next == FoodOrder.Status.PREPARING || next == FoodOrder.Status.CANCELLED;
            case PREPARING -> next == FoodOrder.Status.READY_FOR_PICKUP || next == FoodOrder.Status.CANCELLED;
            case READY_FOR_PICKUP -> next == FoodOrder.Status.FULFILLED || next == FoodOrder.Status.CANCELLED;
            case FULFILLED, CANCELLED -> false;
        };
    }
}
