package com.oursociety.order;

import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class FoodOrderController {
    private final FoodOrderService orders;
    private final CurrentUserService currentUser;

    public FoodOrderController(FoodOrderService orders, CurrentUserService currentUser) {
        this.orders = orders;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OrderResponse place(Authentication authentication, @Valid @RequestBody PlaceRequest request) {
        return OrderResponse.from(orders.place(currentUser.requireUserId(authentication), request.listingId(),
            request.quantity(), request.societyId(), request.paymentMethod(), request.selectedOptionIds(),
            request.specialInstructions(), request.cancellationPolicyAcknowledged()));
    }

    @GetMapping("/mine")
    List<OrderResponse> mine(Authentication authentication) {
        return orders.mine(currentUser.requireUserId(authentication)).stream().map(OrderResponse::from).toList();
    }

    @GetMapping("/{orderId}")
    OrderResponse get(Authentication authentication, @PathVariable UUID orderId) {
        return OrderResponse.from(orders.getForUser(currentUser.requireUserId(authentication), orderId));
    }

    @GetMapping("/received")
    List<OrderResponse> received(Authentication authentication) {
        return orders.received(currentUser.requireUserId(authentication)).stream().map(OrderResponse::from).toList();
    }

    @PatchMapping("/{orderId}/status")
    OrderResponse updateStatus(Authentication authentication, @PathVariable UUID orderId,
                               @Valid @RequestBody StatusRequest request) {
        return OrderResponse.from(orders.updateStatus(currentUser.requireUserId(authentication), orderId, request.status()));
    }

    @PostMapping("/{orderId}/cancel")
    OrderResponse cancel(Authentication authentication, @PathVariable UUID orderId,
                         @Valid @RequestBody(required = false) CancelRequest request) {
        return OrderResponse.from(orders.cancelByResident(currentUser.requireUserId(authentication), orderId,
            request == null ? null : request.quotedChargePaise(), request == null ? null : request.quotedOrderUpdatedAt()));
    }

    /** Returns a server-calculated quote; clients must echo its fee and state version to confirm. */
    @GetMapping("/{orderId}/cancellation-preview")
    CancellationPreview previewCancellation(Authentication authentication, @PathVariable UUID orderId) {
        FoodOrder order = orders.getForUser(currentUser.requireUserId(authentication), orderId);
        CancellationPolicy.Quote quote = orders.previewCancellation(currentUser.requireUserId(authentication), orderId);
        return new CancellationPreview(order.getId(), quote.cancellable(),
            (long) order.getUnitPricePaise() * order.getQuantity(), quote.chargePaise(),
            quote.refundablePaise(), quote.chargePercent(), quote.reason(), quote.freeCancellationDeadline(),
            order.getUpdatedAt(), quote.policyVersion(), order.getPaymentMethod());
    }

    @PostMapping("/{orderId}/cancel-by-chef")
    OrderResponse cancelByChef(Authentication authentication, @PathVariable UUID orderId,
                               @Valid @RequestBody ChefCancellation request) {
        return OrderResponse.from(orders.cancelByChef(currentUser.requireUserId(authentication),orderId,request.reason()));
    }

    @PostMapping("/{orderId}/collect-cash")
    OrderResponse collectCash(Authentication authentication, @PathVariable UUID orderId) {
        return OrderResponse.from(orders.collectCash(currentUser.requireUserId(authentication), orderId));
    }

    public record PlaceRequest(
        @NotNull UUID listingId,
        @Positive int quantity,
        @NotNull UUID societyId,
        FoodOrder.PaymentMethod paymentMethod,
        List<UUID> selectedOptionIds,
        @jakarta.validation.constraints.Size(max=1000) String specialInstructions,
        boolean cancellationPolicyAcknowledged
    ) {
        public PlaceRequest { selectedOptionIds = selectedOptionIds == null ? List.of() : List.copyOf(selectedOptionIds); }
        public PlaceRequest(UUID listingId,int quantity,UUID societyId,FoodOrder.PaymentMethod paymentMethod){this(listingId,quantity,societyId,paymentMethod,List.of(),null,false);}
        public PlaceRequest(UUID listingId,int quantity,UUID societyId,FoodOrder.PaymentMethod paymentMethod,List<UUID> options,String specialInstructions){this(listingId,quantity,societyId,paymentMethod,options,specialInstructions,false);}
    }

    public record StatusRequest(@NotNull FoodOrder.Status status) {}
    public record ChefCancellation(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=512) String reason) {}

    public record OrderResponse(UUID id, UUID societyId, UUID chefId, UUID listingId, String title,
                                String chefName, String pickupInstructions, String residentUnitNumber,
                                int quantity, int unitPricePaise, FoodOrder.Status status, Instant createdAt,
                                FoodOrder.PaymentMethod paymentMethod, FoodOrder.PaymentStatus paymentStatus,
                                String cancellationReason, Instant cancelledAt,
                                String paymentOrderId, String customizationSnapshot, String specialInstructions,
                                Instant acceptedAt, Instant preparingAt, Instant readyForPickupAt, Instant fulfilledAt,
                                Instant updatedAt, String cancellationPolicyVersion, Long cancellationChargePaise,
                                Long cancellationRefundPaise, Instant cancellationWaivedAt) {
        public static OrderResponse from(FoodOrder order) {
            return new OrderResponse(order.getId(), order.getSocietyId(), order.getChef().getId(),
                order.getListing().getId(), order.getListingTitleSnapshot(), order.getChefDisplayNameSnapshot(),
                order.getPickupInstructionsSnapshot(), order.getResidentUnitNumberSnapshot(), order.getQuantity(),
                order.getUnitPricePaise(), order.getStatus(), order.getCreatedAt(), order.getPaymentMethod(),
                order.getPaymentStatus(),order.getCancellationReason(),order.getCancelledAt(),
                order.getPayment() == null ? null : order.getPayment().getProviderOrderId(),
                order.getCustomizationSnapshot(),order.getSpecialInstructions(), order.getAcceptedAt(),
                order.getPreparingAt(), order.getReadyForPickupAt(), order.getFulfilledAt(), order.getUpdatedAt(),
                order.getCancellationPolicyVersion(), order.getCancellationChargePaise(),
                order.getCancellationRefundPaise(), order.getCancellationWaivedAt());
        }
    }

    public record CancelRequest(@jakarta.validation.constraints.PositiveOrZero Long quotedChargePaise,
                                Instant quotedOrderUpdatedAt) {}
    public record CancellationPreview(UUID orderId, boolean cancellable, long orderTotalPaise,
                                      long chargePaise, long refundablePaise, int chargePercent, String reason,
                                      Instant freeCancellationDeadline, Instant quotedOrderUpdatedAt,
                                      String policyVersion, FoodOrder.PaymentMethod paymentMethod) {}
}
