package com.oursociety.order;

import com.oursociety.chef.Chef;
import com.oursociety.listing.Listing;
import com.oursociety.payment.Payment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Stores Marketplace-owned order state and immutable display/price snapshots from placement time. */
@Entity
@Table(name = "societycrave_orders")
public class FoodOrder {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "resident_user_id", nullable = false, length = 36)
    private UUID residentUserId;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "chef_id", nullable = false)
    private Chef chef;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "society_id", nullable = false, length = 36)
    private UUID societyId;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;
    @Column(nullable = false) private int quantity;
    @Column(name = "unit_price_paise", nullable = false) private int unitPricePaise;
    @Column(name = "listing_title_snapshot", nullable = false, length = 255) private String listingTitleSnapshot;
    @Column(name = "chef_display_name_snapshot", nullable = false, length = 255) private String chefDisplayNameSnapshot;
    @Column(name = "pickup_instructions_snapshot", length = 1000) private String pickupInstructionsSnapshot;
    @Column(name = "resident_unit_number_snapshot", length = 128) private String residentUnitNumberSnapshot;
    @Column(name = "customization_snapshot", columnDefinition = "text") private String customizationSnapshot = "[]";
    @Column(name = "special_instructions", length = 1000) private String specialInstructions;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status = Status.PLACED;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 32) private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING) @Column(name = "payment_status", nullable = false, length = 32) private PaymentStatus paymentStatus;
    @OneToOne(mappedBy = "order", fetch = FetchType.LAZY) private Payment payment;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name="cancelled_by_user_id",length=36) private UUID cancelledByUserId;
    @Column(name="cancellation_reason",length=512) private String cancellationReason;
    @Column(name="cancelled_at") private Instant cancelledAt;
    @Column(name="accepted_at") private Instant acceptedAt;
    @Column(name="preparing_at") private Instant preparingAt;
    @Column(name="ready_for_pickup_at") private Instant readyForPickupAt;
    @Column(name="fulfilled_at") private Instant fulfilledAt;
    @Column(name="cancellation_policy_version", length=32) private String cancellationPolicyVersion;
    @Column(name="cancellation_policy_acknowledged_at") private Instant cancellationPolicyAcknowledgedAt;
    @Column(name="cancellation_free_window_minutes") private Integer cancellationFreeWindowMinutes;
    @Column(name="cancellation_after_window_percent") private Integer cancellationAfterWindowPercent;
    @Column(name="cancellation_ready_percent") private Integer cancellationReadyPercent;
    @Column(name="cancellation_charge_paise") private Long cancellationChargePaise;
    @Column(name="cancellation_refund_paise") private Long cancellationRefundPaise;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name="cancellation_waived_by_user_id", length=36) private UUID cancellationWaivedByUserId;
    @Column(name="cancellation_waived_at") private Instant cancellationWaivedAt;
    @Column(name="cancellation_waiver_reason", length=512) private String cancellationWaiverReason;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();

    protected FoodOrder() {}

    public FoodOrder(UUID residentUserId, Listing listing, int quantity, String residentUnitNumber,
                     PaymentMethod paymentMethod) {
        this(residentUserId, listing, quantity, residentUnitNumber, paymentMethod, listing.getPricePaise(), "[]", null);
    }

    public FoodOrder(UUID residentUserId, Listing listing, int quantity, String residentUnitNumber,
                     PaymentMethod paymentMethod, int unitPricePaise, String customizationSnapshot,
                     String specialInstructions) {
        this.residentUserId = residentUserId;
        this.chef = listing.getChef();
        this.societyId = listing.getSocietyId();
        this.listing = listing;
        this.quantity = quantity;
        this.unitPricePaise = unitPricePaise;
        this.listingTitleSnapshot = listing.getTitle();
        this.chefDisplayNameSnapshot = listing.getChef().getDisplayName();
        this.pickupInstructionsSnapshot = listing.getPickupInstructions();
        this.residentUnitNumberSnapshot = residentUnitNumber;
        this.customizationSnapshot = customizationSnapshot;
        this.specialInstructions = specialInstructions;
        this.paymentMethod = paymentMethod;
        this.paymentStatus = paymentMethod == PaymentMethod.CASH_ON_PICKUP
            ? PaymentStatus.UNPAID : PaymentStatus.PENDING;
    }

    public UUID getId(){return id;}
    public UUID getResidentUserId(){return residentUserId;}
    public Chef getChef(){return chef;}
    public UUID getSocietyId(){return societyId;}
    public Listing getListing(){return listing;}
    public int getQuantity(){return quantity;}
    public int getUnitPricePaise(){return unitPricePaise;}
    public String getListingTitleSnapshot(){return listingTitleSnapshot;}
    public String getChefDisplayNameSnapshot(){return chefDisplayNameSnapshot;}
    public String getPickupInstructionsSnapshot(){return pickupInstructionsSnapshot;}
    public String getResidentUnitNumberSnapshot(){return residentUnitNumberSnapshot;}
    public String getCustomizationSnapshot(){return customizationSnapshot;}
    public String getSpecialInstructions(){return specialInstructions;}
    public Status getStatus(){return status;}
    public PaymentMethod getPaymentMethod(){return paymentMethod;}
    public PaymentStatus getPaymentStatus(){return paymentStatus;}
    public Payment getPayment(){return payment;}
    public Instant getCreatedAt(){return createdAt;}
    public UUID getCancelledByUserId(){return cancelledByUserId;}
    public String getCancellationReason(){return cancellationReason;}
    public Instant getCancelledAt(){return cancelledAt;}
    public Instant getAcceptedAt(){return acceptedAt;}
    public Instant getPreparingAt(){return preparingAt;}
    public Instant getReadyForPickupAt(){return readyForPickupAt;}
    public Instant getFulfilledAt(){return fulfilledAt;}
    public Instant getUpdatedAt(){return updatedAt;}
    public String getCancellationPolicyVersion(){return cancellationPolicyVersion;}
    public Instant getCancellationPolicyAcknowledgedAt(){return cancellationPolicyAcknowledgedAt;}
    public Integer getCancellationFreeWindowMinutes(){return cancellationFreeWindowMinutes;}
    public Integer getCancellationAfterWindowPercent(){return cancellationAfterWindowPercent;}
    public Integer getCancellationReadyPercent(){return cancellationReadyPercent;}
    public Long getCancellationChargePaise(){return cancellationChargePaise;}
    public Long getCancellationRefundPaise(){return cancellationRefundPaise;}
    public UUID getCancellationWaivedByUserId(){return cancellationWaivedByUserId;}
    public Instant getCancellationWaivedAt(){return cancellationWaivedAt;}
    public String getCancellationWaiverReason(){return cancellationWaiverReason;}

    public void attachPayment(Payment payment) { this.payment = payment; }
    /** Records the first authoritative timestamp for each preparation stage. */
    public void transitionTo(Status status) {
        Instant now = Instant.now();
        this.status = status;
        if (status == Status.ACCEPTED && acceptedAt == null) acceptedAt = now;
        if (status == Status.PREPARING && preparingAt == null) preparingAt = now;
        if (status == Status.READY_FOR_PICKUP && readyForPickupAt == null) readyForPickupAt = now;
        if (status == Status.FULFILLED && fulfilledAt == null) fulfilledAt = now;
        this.updatedAt = now;
    }
    public void applyCancellationPolicy(CancellationPolicy.Snapshot snapshot) {
        this.cancellationPolicyVersion = snapshot.version();
        this.cancellationFreeWindowMinutes = snapshot.freeWindowMinutes();
        this.cancellationAfterWindowPercent = snapshot.afterWindowPercent();
        this.cancellationReadyPercent = snapshot.readyPercent();
    }
    public void acknowledgeCancellationPolicy(Instant acknowledgedAt) { this.cancellationPolicyAcknowledgedAt = acknowledgedAt; }
    /** Persists the confirmed customer-side charge/refund snapshot with the terminal cancellation state. */
    public void cancel(UUID actorUserId, String reason, long chargePaise, long refundPaise) {
        this.status=Status.CANCELLED; this.cancelledByUserId=actorUserId; this.cancellationReason=reason;
        this.cancellationChargePaise=chargePaise; this.cancellationRefundPaise=refundPaise;
        this.cancelledAt=Instant.now(); this.updatedAt=this.cancelledAt;
    }
    /** Keeps payment-expiry cancellation compatible with orders that never entered fulfilment. */
    public void cancel(UUID actorUserId, String reason) { cancel(actorUserId, reason, 0L, 0L); }
    /** Records an audited waiver while setting the revised customer refund target for reconciliation. */
    public void waiveCancellationCharge(UUID adminId, String reason, long revisedRefundPaise) {
        this.cancellationWaivedByUserId = adminId; this.cancellationWaivedAt = Instant.now();
        this.cancellationWaiverReason = reason; this.cancellationChargePaise = 0L;
        this.cancellationRefundPaise = revisedRefundPaise;
    }
    public void markPaid() { this.paymentStatus = PaymentStatus.PAID; this.updatedAt = Instant.now(); }
    public void markPaymentFailed() { this.paymentStatus = PaymentStatus.FAILED; this.updatedAt = Instant.now(); }
    public void markCashCollected() { this.paymentStatus = PaymentStatus.COLLECTED; this.updatedAt = Instant.now(); }

    public enum Status { PLACED, ACCEPTED, PREPARING, READY_FOR_PICKUP, FULFILLED, CANCELLED }
    public enum PaymentMethod { RAZORPAY, CASH_ON_PICKUP }
    public enum PaymentStatus { UNPAID, PENDING, PAID, COLLECTED, FAILED }
}
