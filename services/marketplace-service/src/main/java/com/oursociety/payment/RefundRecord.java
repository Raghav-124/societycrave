package com.oursociety.payment;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

/** Durable local refund intent and provider outcome, keyed for safe recovery after interrupted requests. */
@Entity
@Table(name="societycrave_refunds", uniqueConstraints={
    @UniqueConstraint(name="uk_sc_refund_idempotency",columnNames="idempotency_key"),
    @UniqueConstraint(name="uk_sc_refund_provider_id",columnNames="provider_refund_id")
},indexes=@Index(name="idx_sc_refund_status",columnList="status,created_at"))
public class RefundRecord {
    @Id @GeneratedValue(strategy=GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR) private UUID id;
    @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="payment_id",nullable=false) private Payment payment;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name="order_id",nullable=false,length=36) private UUID orderId;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name="requested_by_user_id",nullable=false,length=36) private UUID requestedByUserId;
    @Column(name="amount_paise",nullable=false) private long amountPaise;
    @Column(nullable=false,length=512) private String reason;
    @Column(name="idempotency_key",nullable=false,length=64) private String idempotencyKey;
    @Column(name="provider_refund_id",length=128) private String providerRefundId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=32) private Status status=Status.REQUESTED;
    @Column(nullable=false) private Instant createdAt=Instant.now();
    @Column(nullable=false) private Instant updatedAt=Instant.now();
    protected RefundRecord(){}
    public RefundRecord(Payment payment,UUID orderId,UUID user,long amount,String reason,String key){this.payment=payment;this.orderId=orderId;this.requestedByUserId=user;this.amountPaise=amount;this.reason=reason;this.idempotencyKey=key;}
    public UUID getId(){return id;} public Payment getPayment(){return payment;} public UUID getOrderId(){return orderId;} public UUID getRequestedByUserId(){return requestedByUserId;} public long getAmountPaise(){return amountPaise;} public String getReason(){return reason;} public String getIdempotencyKey(){return idempotencyKey;} public String getProviderRefundId(){return providerRefundId;} public Status getStatus(){return status;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
    public void applyProviderResult(String id,Status status){
        if ((this.status == Status.PROCESSED || this.status == Status.FAILED) && this.status != status) return;
        this.providerRefundId=id;this.status=status;this.updatedAt=Instant.now();
    }
    public enum Status{REQUESTED,PENDING,PROCESSED,FAILED,SUBMISSION_UNKNOWN}
}
