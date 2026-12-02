package com.oursociety.payment;

import com.oursociety.order.FoodOrder;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** One payment record per order; all amounts are integer paise and provider status is explicit. */
@Entity
@Table(name = "societycrave_payments", uniqueConstraints = {
    @UniqueConstraint(name = "uk_sc_marketplace_payment_order", columnNames = "order_id"),
    @UniqueConstraint(name = "uk_sc_marketplace_payment_provider_order", columnNames = "provider_order_id")
})
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @OneToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "order_id", nullable = false)
    private FoodOrder order;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Provider provider;
    @Column(name = "provider_order_id", length = 128) private String providerOrderId;
    @Column(name = "provider_payment_id", length = 128) private String providerPaymentId;
    @Column(name = "amount_paise", nullable = false) private int amountPaise;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status;
    @Column(nullable = false) private boolean signatureVerified;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();

    protected Payment() {}

    public Payment(FoodOrder order, Provider provider, String providerOrderId, int amountPaise, Status status) {
        this.order = order;
        this.provider = provider;
        this.providerOrderId = providerOrderId;
        this.amountPaise = amountPaise;
        this.status = status;
        order.attachPayment(this);
    }

    public UUID getId(){return id;}
    public FoodOrder getOrder(){return order;}
    public Provider getProvider(){return provider;}
    public String getProviderOrderId(){return providerOrderId;}
    public String getProviderPaymentId(){return providerPaymentId;}
    public int getAmountPaise(){return amountPaise;}
    public Status getStatus(){return status;}
    public boolean isSignatureVerified(){return signatureVerified;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}

    public void capture(String providerPaymentId, boolean signatureVerified) {
        if (status == Status.CANCELLED || status == Status.FAILED) return;
        if (status == Status.CAPTURED) {
            if (this.providerPaymentId != null && this.providerPaymentId.equals(providerPaymentId)) return;
            throw new IllegalStateException("A different provider payment is already captured for this order");
        }
        this.providerPaymentId = providerPaymentId;
        this.signatureVerified = signatureVerified;
        this.status = Status.CAPTURED;
        this.updatedAt = Instant.now();
    }

    public void authorize(String providerPaymentId) {
        if (status != Status.CREATED && status != Status.AUTHORIZED) return;
        this.providerPaymentId = providerPaymentId;
        this.status = Status.AUTHORIZED;
        this.updatedAt = Instant.now();
    }

    public void fail(String providerPaymentId) {
        if (status != Status.CREATED && status != Status.AUTHORIZED) return;
        this.providerPaymentId = providerPaymentId;
        this.status = Status.FAILED;
        this.updatedAt = Instant.now();
    }

    public void cancel() {
        this.status = Status.CANCELLED;
        this.updatedAt = Instant.now();
    }

    public void collectCash() {
        if (provider != Provider.CASH || status != Status.CREATED) return;
        this.status = Status.COLLECTED;
        this.updatedAt = Instant.now();
    }

    public boolean canReceiveProviderUpdate() {
        return status == Status.CREATED || status == Status.AUTHORIZED;
    }

    public enum Provider { RAZORPAY, CASH }
    public enum Status { CREATED, AUTHORIZED, CAPTURED, FAILED, COLLECTED, CANCELLED }
}
