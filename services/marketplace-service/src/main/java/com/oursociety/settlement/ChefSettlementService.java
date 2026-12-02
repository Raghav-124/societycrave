package com.oursociety.settlement;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.payment.RefundService;
import com.oursociety.payment.RefundRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Computes eligible chef earnings from fulfilled, paid orders and records manual settlement evidence. */
@Service
public class ChefSettlementService {
    private final ChefSettlementRepository settlements;
    private final FoodOrderRepository orders;
    private final ChefService chefs;
    private final RefundService refunds;

    @Autowired
    public ChefSettlementService(ChefSettlementRepository settlements, FoodOrderRepository orders, ChefService chefs,
                                 RefundService refunds) {
        this.settlements = settlements;
        this.orders = orders;
        this.chefs = chefs;
        this.refunds = refunds;
    }

    public ChefSettlementService(ChefSettlementRepository settlements, FoodOrderRepository orders, ChefService chefs) {
        this.settlements = settlements;
        this.orders = orders;
        this.chefs = chefs;
        this.refunds = null;
    }

    @Transactional(readOnly = true)
    public Earnings earnings(UUID userId) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        long eligible = orders.findAllByChefOrderByCreatedAtDesc(chef).stream().mapToLong(this::eligibleAmount).sum();
        long settled = settlements.sumSettled(userId);
        List<SettlementResponse> history = settlements.findAllByChefUserIdOrderByRecordedAtDesc(userId).stream()
            .map(SettlementResponse::from)
            .toList();
        return new Earnings(eligible, settled, Math.max(0, eligible - settled), history);
    }

    @Transactional
    public SettlementResponse record(UUID adminId, UUID orderId, String reference, String note) {
        FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        long amount = eligibleAmount(order);
        if (amount <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Only paid fulfilled orders or fully reconciled retained cancellation amounts are settlement eligible");
        }
        if (settlements.existsByOrderId(orderId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order was already recorded as settled");
        }

        String cleanReference = reference == null ? "" : reference.trim();
        if (cleanReference.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Manual settlement reference is required");
        }
        ChefSettlement settlement = settlements.saveAndFlush(new ChefSettlement(order,
            order.getChef().getUserId(), amount, cleanReference, adminId, note == null ? "" : note.trim()));
        return SettlementResponse.from(settlement);
    }

    /** Includes only money actually collected and reconciled; pending refunds and cash assessments are excluded. */
    private long eligibleAmount(FoodOrder order) {
        long gross = (long) order.getUnitPricePaise() * order.getQuantity();
        if (order.getStatus() == FoodOrder.Status.FULFILLED
                && (order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID
                || order.getPaymentStatus() == FoodOrder.PaymentStatus.COLLECTED)) return gross;
        if (order.getStatus() != FoodOrder.Status.CANCELLED || order.getPaymentMethod() != FoodOrder.PaymentMethod.RAZORPAY
                || order.getPaymentStatus() != FoodOrder.PaymentStatus.PAID || order.getCancellationPolicyVersion() == null
                || order.getCancellationWaivedAt() != null || refunds == null) return 0L;
        var records = refunds.forOrder(order.getId());
        if (records.stream().anyMatch(record -> record.getStatus() == RefundRecord.Status.REQUESTED
                || record.getStatus() == RefundRecord.Status.PENDING
                || record.getStatus() == RefundRecord.Status.SUBMISSION_UNKNOWN)) return 0L;
        long actuallyRefunded = records.stream().filter(record -> record.getStatus() == RefundRecord.Status.PROCESSED)
                .mapToLong(RefundRecord::getAmountPaise).sum();
        long expectedRefund = order.getCancellationRefundPaise() == null ? 0L : order.getCancellationRefundPaise();
        if (actuallyRefunded < expectedRefund) return 0L;
        return Math.max(0L, gross - Math.min(gross, actuallyRefunded));
    }

    @Transactional(readOnly = true)
    public Page<SettlementResponse> pageForAdmin(String pattern, Pageable pageable) {
        return settlements.findAllWithOrder(pattern, pageable).map(SettlementResponse::from);
    }

    public record Earnings(long eligiblePaise, long recordedSettledPaise, long pendingPaise,
                           List<SettlementResponse> history) {}

    public record SettlementResponse(UUID id, UUID orderId, UUID chefUserId, long amountPaise,
                                     String externalReference, UUID recordedByUserId, String note,
                                     java.time.Instant recordedAt) {
        static SettlementResponse from(ChefSettlement settlement) {
            return new SettlementResponse(settlement.getId(), settlement.getOrder().getId(),
                settlement.getChefUserId(), settlement.getAmountPaise(), settlement.getExternalReference(),
                settlement.getRecordedByUserId(), settlement.getNote(), settlement.getRecordedAt());
        }
    }
}
