package com.oursociety.admin;

import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingController;
import com.oursociety.listing.ListingRepository;
import com.oursociety.listing.ListingService;
import com.oursociety.chef.ChefRepository;
import com.oursociety.chef.Chef;
import com.oursociety.order.FoodOrderController;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.complaint.Complaint;
import com.oursociety.complaint.ComplaintService;
import com.oursociety.security.CurrentUserService;
import com.oursociety.settlement.ChefSettlementService;
import com.oursociety.payment.RefundService;
import com.oursociety.payment.RefundRecord;
import com.oursociety.payment.PaymentController;
import com.oursociety.payment.Payment;
import com.oursociety.payment.PaymentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestParam;

/** Marketplace admin API; the filter chain authorizes it and each action records its actor. */
@RestController
@RequestMapping("/api/admin/marketplace")
public class MarketplaceAdminController {
    private final ListingRepository listings;
    private final ListingService listingService;
    private final FoodOrderRepository orders;
    private final ComplaintService complaints;
    private final ChefSettlementService settlements;
    private final CurrentUserService currentUser;
    private final RefundService refunds;
    private final ChefRepository chefs;
    private final PaymentRepository payments;
    private final AdminActionAuditRepository audit;

    public MarketplaceAdminController(
        ListingRepository listings,
        ListingService listingService,
        FoodOrderRepository orders,
        ComplaintService complaints,
        ChefSettlementService settlements,
        CurrentUserService currentUser,
        RefundService refunds,
        ChefRepository chefs,
        PaymentRepository payments,
        AdminActionAuditRepository audit
    ) {
        this.listings = listings;
        this.listingService = listingService;
        this.orders = orders;
        this.complaints = complaints;
        this.settlements = settlements;
        this.currentUser = currentUser;
        this.refunds = refunds;
        this.chefs=chefs;
        this.payments=payments;
        this.audit=audit;
    }

    @GetMapping("/listings")
    @Transactional(readOnly = true)
    ResponseEntity<List<ListingController.ListingResponse>> listings(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q, @RequestParam(required = false) Listing.Status status) {
        return AdminPageSupport.response(listings.searchForAdmin(pattern(q), status,
            AdminPageSupport.pageable(page, size)).map(ListingController.ListingResponse::from));
    }

    @GetMapping("/chefs")
    @Transactional(readOnly = true)
    ResponseEntity<List<ChefResponse>> chefs(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, @RequestParam(required = false) String q) {
        return AdminPageSupport.response(chefs.searchForAdmin(pattern(q), AdminPageSupport.pageable(page, size))
            .map(ChefResponse::from));
    }

    @GetMapping("/payments")
    @Transactional(readOnly = true)
    ResponseEntity<List<AdminPaymentResponse>> payments(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, @RequestParam(required = false) Payment.Provider provider,
            @RequestParam(required = false) Payment.Status status) {
        return AdminPageSupport.response(payments.findAllWithOrder(provider, status,
            AdminPageSupport.pageable(page, size)).map(AdminPaymentResponse::from));
    }

    @GetMapping("/audit")
    @Transactional(readOnly = true)
    List<AuditResponse> audit() {
        return audit.findTop100ByOrderByCreatedAtDesc().stream().map(AuditResponse::from).toList();
    }

    @PostMapping("/listings/{listingId}/deactivate")
    @Transactional
    ListingController.ListingResponse deactivate(Authentication auth, @PathVariable UUID listingId) {
        Listing listing = listingService.deactivateByAdmin(listingId);
        record(auth, "LISTING_DEACTIVATED", "LISTING", listingId.toString(), "status=INACTIVE");
        return ListingController.ListingResponse.from(listing);
    }

    @GetMapping("/orders")
    @Transactional(readOnly = true)
    ResponseEntity<List<FoodOrderController.OrderResponse>> orders(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, @RequestParam(required = false) String q,
            @RequestParam(required = false) com.oursociety.order.FoodOrder.Status status,
            @RequestParam(required = false) com.oursociety.order.FoodOrder.PaymentStatus paymentStatus) {
        return AdminPageSupport.response(orders.findAllForAdmin(pattern(q), status, paymentStatus,
            AdminPageSupport.pageable(page, size)).map(FoodOrderController.OrderResponse::from));
    }

    @GetMapping("/complaints")
    ResponseEntity<List<ComplaintService.ComplaintDetails>> complaints(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, @RequestParam(required = false) String q,
            @RequestParam(required = false) Complaint.Status status) {
        return AdminPageSupport.response(complaints.pageForAdmin(pattern(q), status,
            AdminPageSupport.pageable(page, size)));
    }

    @GetMapping("/complaints/{id}")
    ComplaintService.ComplaintDetails complaint(@PathVariable UUID id) { return complaints.adminDetail(id); }

    @PatchMapping("/complaints/{id}")
    ComplaintService.ComplaintDetails updateComplaint(Authentication auth, @PathVariable UUID id,
                                                       @Valid @RequestBody ComplaintUpdate request) {
        var result=complaints.update(currentUser.requireUserId(auth), id, request.status(), request.note());
        record(auth,"COMPLAINT_UPDATED","COMPLAINT",id.toString(),"status="+request.status().name());
        return result;
    }

    @GetMapping("/settlements")
    ResponseEntity<List<ChefSettlementService.SettlementResponse>> settlements(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q) {
        return AdminPageSupport.response(settlements.pageForAdmin(pattern(q), AdminPageSupport.pageable(page, size)));
    }

    @PostMapping("/settlements")
    ChefSettlementService.SettlementResponse recordSettlement(Authentication auth, @Valid @RequestBody SettlementRequest request) {
        var result=settlements.record(currentUser.requireUserId(auth), request.orderId(), request.externalReference(), request.note());
        record(auth,"SETTLEMENT_RECORDED","ORDER",request.orderId().toString(),"amountPaise="+result.amountPaise());
        return result;
    }

    @GetMapping("/refunds")
    ResponseEntity<List<PaymentController.RefundResponse>> refunds(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, @RequestParam(required = false) String q,
            @RequestParam(required = false) RefundRecord.Status status) {
        return AdminPageSupport.response(refunds.pageForAdmin(status, pattern(q), AdminPageSupport.pageable(page, size))
            .map(PaymentController.RefundResponse::from));
    }

    @PostMapping("/refunds")
    PaymentController.RefundResponse requestRefund(Authentication auth,@Valid @RequestBody RefundRequest request){
        RefundRecord refund=refunds.requestAdminRefund(currentUser.requireUserId(auth),request.orderId(),request.amountPaise(),request.reason(),request.idempotencyKey());
        record(auth,"REFUND_REQUESTED","ORDER",request.orderId().toString(),"refundId="+refund.getId()+"; amountPaise="+refund.getAmountPaise());
        return PaymentController.RefundResponse.from(refund);
    }

    @PostMapping("/refunds/{refundId}/retry")
    PaymentController.RefundResponse retryRefund(Authentication auth,@PathVariable UUID refundId){
        RefundRecord refund=refunds.retryAdminRefund(refundId);
        record(auth,"REFUND_RETRIED","REFUND",refundId.toString(),"status="+refund.getStatus().name());
        return PaymentController.RefundResponse.from(refund);
    }

    private void record(Authentication auth,String action,String targetType,String targetId,String detail) {
        audit.save(new AdminActionAudit(currentUser.requireUserId(auth),action,targetType,targetId,detail));
    }

    private static String pattern(String query) {
        if (query == null || query.isBlank()) return null;
        if (query.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search text must be 128 characters or fewer");
        }
        return "%" + query.trim().toLowerCase(java.util.Locale.ROOT) + "%";
    }

    public record AdminPaymentResponse(UUID paymentId, UUID orderId, UUID residentUserId, String provider,
                                       String providerOrderId, String providerPaymentId, int amountPaise,
                                       String status, boolean signatureVerified, java.time.Instant createdAt,
                                       java.time.Instant updatedAt) {
        static AdminPaymentResponse from(Payment payment) {
            return new AdminPaymentResponse(payment.getId(),payment.getOrder().getId(),payment.getOrder().getResidentUserId(),
                payment.getProvider().name(),payment.getProviderOrderId(),payment.getProviderPaymentId(),payment.getAmountPaise(),
                payment.getStatus().name(),payment.isSignatureVerified(),payment.getCreatedAt(),payment.getUpdatedAt());
        }
    }
    public record AuditResponse(UUID id,UUID actorUserId,String action,String targetType,String targetId,String detail,java.time.Instant createdAt) {
        static AuditResponse from(AdminActionAudit item){return new AuditResponse(item.getId(),item.getActorUserId(),item.getAction(),item.getTargetType(),item.getTargetId(),item.getDetail(),item.getCreatedAt());}
    }

    public record ComplaintUpdate(@NotNull Complaint.Status status, @NotBlank @Size(max=4000) String note) {}
    public record SettlementRequest(@NotNull UUID orderId, @NotBlank @Size(max=128) String externalReference,
                                    @Size(max=1000) String note) {}
    public record RefundRequest(@NotNull UUID orderId,@jakarta.validation.constraints.Positive long amountPaise,
                                @NotBlank @Size(max=512) String reason,@NotBlank @Size(max=64) String idempotencyKey) {}
    public record ChefResponse(UUID id,UUID userId,UUID societyId,String displayName,String profilePhotoUrl,String bio,
                               String cuisineSpecialties,String foodCategories,String pickupInstructions,java.time.Instant createdAt){
        static ChefResponse from(Chef c){
            String photo=c.getPhotoUpdatedAt()==null?null:"/api/marketplace/chefs/"+c.getId()+"/photo?v="+c.getPhotoUpdatedAt().toEpochMilli();
            return new ChefResponse(c.getId(),c.getUserId(),c.getSocietyId(),c.getDisplayName(),photo,c.getBio(),
                c.getCuisineSpecialties(),c.getFoodCategories(),c.getPickupInstructions(),c.getCreatedAt());
        }
    }
}
