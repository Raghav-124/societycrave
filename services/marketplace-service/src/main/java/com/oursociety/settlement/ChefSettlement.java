package com.oursociety.settlement;

import com.oursociety.order.FoodOrder;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

/** Records a manually confirmed settlement reference; it does not represent an automated bank transfer. */
@Entity
@Table(name = "societycrave_chef_settlements", uniqueConstraints = @UniqueConstraint(name = "uk_sc_settlement_order", columnNames = "order_id"), indexes = @Index(name = "idx_sc_settlement_chef", columnList = "chef_user_id,recorded_at"))
public class ChefSettlement {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR) private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "order_id", nullable = false) private FoodOrder order;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "chef_user_id", nullable = false, length = 36) private UUID chefUserId;
    @Column(name = "amount_paise", nullable = false) private long amountPaise;
    @Column(name = "external_reference", nullable = false, length = 128) private String externalReference;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "recorded_by_user_id", nullable = false, length = 36) private UUID recordedByUserId;
    @Column(nullable = false, length = 1000) private String note;
    @Column(name = "recorded_at", nullable = false) private Instant recordedAt = Instant.now();
    protected ChefSettlement() {}
    public ChefSettlement(FoodOrder order, UUID chefUserId, long amount, String reference, UUID admin, String note) {
        this.order=order; this.chefUserId=chefUserId; this.amountPaise=amount; this.externalReference=reference;
        this.recordedByUserId=admin; this.note=note;
    }
    public UUID getId(){return id;} public FoodOrder getOrder(){return order;} public UUID getChefUserId(){return chefUserId;}
    public long getAmountPaise(){return amountPaise;} public String getExternalReference(){return externalReference;}
    public UUID getRecordedByUserId(){return recordedByUserId;} public String getNote(){return note;} public Instant getRecordedAt(){return recordedAt;}
}
