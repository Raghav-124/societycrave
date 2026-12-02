package com.oursociety.admin;

import com.oursociety.order.CashCancellationAssessment;
import com.oursociety.order.CashCancellationAssessmentRepository;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.payment.RefundService;
import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Provides a reasoned, audited admin waiver without exposing payment credentials or changing order ownership. */
@RestController
@RequestMapping("/api/admin/marketplace/orders")
public class OrderCancellationAdminController {
    private final FoodOrderRepository orders;
    private final CashCancellationAssessmentRepository cashAssessments;
    private final CurrentUserService users;
    private final AdminActionAuditRepository audit;
    private final RefundService refunds;

    public OrderCancellationAdminController(FoodOrderRepository orders,
            CashCancellationAssessmentRepository cashAssessments, CurrentUserService users,
            AdminActionAuditRepository audit, RefundService refunds) {
        this.orders = orders;
        this.cashAssessments = cashAssessments;
        this.users = users;
        this.audit = audit;
        this.refunds = refunds;
    }

    /** Waives only a persisted cancellation charge; an online waiver schedules the remaining refund idempotently. */
    @PostMapping("/{orderId}/waive-cancellation-charge")
    @Transactional
    WaiverResponse waive(Authentication authentication, @PathVariable UUID orderId,
                         @Valid @RequestBody WaiverRequest request) {
        UUID adminId = users.requireUserId(authentication);
        FoodOrder order = orders.findByIdForUpdate(orderId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() != FoodOrder.Status.CANCELLED || order.getCancellationChargePaise() == null
                || order.getCancellationChargePaise() <= 0 || order.getCancellationWaivedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No active cancellation charge can be waived");
        }
        long previousCharge = order.getCancellationChargePaise();
        String reason = request.reason().trim();
        if (order.getPaymentMethod() == FoodOrder.PaymentMethod.RAZORPAY
                && order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID) {
            long supplementalRefund = refunds.remainingCapturedPaise(orderId);
            if (supplementalRefund > 0 && supplementalRefund < 100) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The provider minimum prevents safely waiving this small cancellation charge");
            refunds.requestAdminRefundAfterCommit(adminId, orderId, supplementalRefund,
                    "Admin cancellation-charge waiver: " + reason, "sc-waive-" + orderId);
        } else if (order.getPaymentMethod() == FoodOrder.PaymentMethod.CASH_ON_PICKUP) {
            CashCancellationAssessment assessment = cashAssessments.findByOrderIdForUpdate(orderId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.CONFLICT, "Cash assessment record is unavailable"));
            assessment.waive(adminId, reason);
        }
        long revisedRefund = order.getPaymentStatus() == FoodOrder.PaymentStatus.PAID
                ? (long) order.getUnitPricePaise() * order.getQuantity() : 0L;
        order.waiveCancellationCharge(adminId, reason, revisedRefund);
        audit.save(new AdminActionAudit(adminId, "CANCELLATION_CHARGE_WAIVED", "ORDER", orderId.toString(),
                "amountPaise=" + previousCharge + "; reason=" + reason));
        return new WaiverResponse(orderId, previousCharge, revisedRefund, order.getPaymentMethod().name());
    }

    public record WaiverRequest(@NotBlank @Size(max = 512) String reason) {}
    public record WaiverResponse(UUID orderId, long waivedAmountPaise, long revisedRefundPaise, String paymentMethod) {}
}
