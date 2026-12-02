package com.oursociety.payment;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.oursociety.security.CurrentUserService;
import com.oursociety.order.FoodOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;
    private final CurrentUserService currentUser;
    private final RefundService refunds;
    private final FoodOrderService orders;

    public PaymentController(PaymentService payments, CurrentUserService currentUser, RefundService refunds, FoodOrderService orders) {
        this.payments = payments;
        this.currentUser = currentUser;
        this.refunds = refunds;
        this.orders = orders;
    }

    @PostMapping({"/razorpay/orders", "/razorpay/orders/{orderId}"})
    PaymentResponse createRazorpayOrder(
        Authentication authentication,
        @PathVariable(required = false) UUID orderId,
        @Valid @RequestBody(required = false) CreateRequest request
    ) {
        UUID selectedOrderId = orderId != null ? orderId : request == null ? null : request.orderId();
        if (selectedOrderId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "orderId is required");
        }
        return PaymentResponse.from(payments.createRazorpayOrder(currentUser.requireUserId(authentication), selectedOrderId), payments.publicKeyId());
    }

    @PostMapping("/razorpay/verify")
    PaymentResponse verify(Authentication authentication, @Valid @RequestBody VerifyRequest request) {
        Payment payment = payments.verify(currentUser.requireUserId(authentication), request.orderId(),
            request.providerOrderId(), request.providerPaymentId(), request.signature());
        return PaymentResponse.from(payment, payments.publicKeyId());
    }

    @PostMapping("/webhook/razorpay")
    ResponseEntity<Void> webhook(
        @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
        @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId,
        @RequestBody byte[] payload
    ) {
        payments.reconcileWebhook(eventId, signature, payload);
        return ResponseEntity.noContent().build();
    }

    @org.springframework.web.bind.annotation.GetMapping("/orders/{orderId}/refunds")
    java.util.List<RefundResponse> refundHistory(Authentication auth,@PathVariable UUID orderId) {
        UUID user=currentUser.requireUserId(auth); orders.getForUser(user,orderId);
        return refunds.forOrder(orderId).stream().map(RefundResponse::from).toList();
    }

    public record CreateRequest(@NotNull UUID orderId) {}
    public record VerifyRequest(
        @NotNull UUID orderId,
        @NotBlank @JsonAlias({"razorpayOrderId", "razorpay_order_id"}) String providerOrderId,
        @NotBlank @JsonAlias({"razorpayPaymentId", "razorpay_payment_id"}) String providerPaymentId,
        @NotBlank @JsonAlias({"razorpaySignature", "razorpay_signature"}) String signature
    ) {}

    public record PaymentResponse(UUID id, UUID orderId, UUID paymentId, String provider, String providerOrderId,
                                  String providerPaymentId, int amountPaise, String status, boolean signatureVerified,
                                  String publicKeyId) {
        static PaymentResponse from(Payment payment, String publicKeyId) {
            return new PaymentResponse(payment.getId(), payment.getOrder().getId(), payment.getId(),
                payment.getProvider().name(), payment.getProviderOrderId(), payment.getProviderPaymentId(),
                payment.getAmountPaise(), payment.getStatus().name(),
                payment.isSignatureVerified(), publicKeyId);
        }
    }
    public record RefundResponse(UUID id,UUID orderId,long amountPaise,String reason,String status,String providerRefundId,java.time.Instant createdAt,java.time.Instant updatedAt) {
        public static RefundResponse from(RefundRecord r){return new RefundResponse(r.getId(),r.getOrderId(),r.getAmountPaise(),r.getReason(),r.getStatus().name(),r.getProviderRefundId(),r.getCreatedAt(),r.getUpdatedAt());}
    }
}
