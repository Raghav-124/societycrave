package com.oursociety.order;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import com.oursociety.payment.PaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class FoodOrderServiceTest {
    @Mock
    private FoodOrderRepository orders;

    @Mock
    private ListingRepository listings;

    @Mock
    private ChefService chefs;

    @Mock
    private IdentityClient identity;

    @Mock
    private PaymentService payments;

    @Mock
    private com.oursociety.payment.RefundService refunds;

    @Mock private CancellationPolicy cancellationPolicy;
    @Mock private CashCancellationAssessmentRepository cashAssessments;

    @InjectMocks
    private FoodOrderService foodOrders;

    @Test
    void rejectsOrderWhoseTotalExceedsSupportedPaymentAmount() {
        UUID userId = UUID.randomUUID();
        UUID societyId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        Chef chef = new Chef(UUID.randomUUID(), societyId, "Chef", null, "Home cooking", "Indian", "Meals", "Lobby");
        Listing listing = new Listing(chef, "Meal", "Fresh", 1_500_000_000, 3, "Lobby");
        listing.setStatus(Listing.Status.ACTIVE);

        when(identity.requireActiveMembership(userId, societyId))
            .thenReturn(new IdentityClient.ActiveMembership(userId, societyId, "A-101", true));
        when(listings.findByIdForUpdate(listingId)).thenReturn(Optional.of(listing));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> foodOrders.place(userId, listingId, 2, societyId, FoodOrder.PaymentMethod.CASH_ON_PICKUP,
                java.util.List.of(), null, true));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals(3, listing.getAvailableQuantity());
        verify(orders, never()).saveAndFlush(any());
        verify(payments, never()).initialize(any());
    }

    @Test
    void allowsAnOrderResidentToReadTheirOrderDetails() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        FoodOrder order = org.mockito.Mockito.mock(FoodOrder.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(userId);

        assertSame(order, foodOrders.getForUser(userId, orderId));
    }

    @Test
    void hidesOrderDetailsFromUsersWhoAreNeitherResidentNorOwningChef() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Chef orderChef = org.mockito.Mockito.mock(Chef.class);
        Chef otherChef = org.mockito.Mockito.mock(Chef.class);
        FoodOrder order = org.mockito.Mockito.mock(FoodOrder.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(UUID.randomUUID());
        when(order.getChef()).thenReturn(orderChef);
        when(orderChef.getId()).thenReturn(UUID.randomUUID());
        when(chefs.requireOwnedActiveChef(userId)).thenReturn(otherChef);
        when(otherChef.getId()).thenReturn(UUID.randomUUID());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> foodOrders.getForUser(userId, orderId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void rejectsStaleCancellationQuoteWithoutChangingOrderOrInventory() {
        UUID userId=UUID.randomUUID(), orderId=UUID.randomUUID(), society=UUID.randomUUID();
        FoodOrder order=readyOrder(userId,society,FoodOrder.PaymentMethod.RAZORPAY);
        org.springframework.test.util.ReflectionTestUtils.setField(order,"id",orderId);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(cancellationPolicy.quote(eq(order),any())).thenReturn(new CancellationPolicy.Quote(true,4_800,19_200,20,
            "Ready for pickup",null,"v1"));

        ResponseStatusException exception=assertThrows(ResponseStatusException.class,
            ()->foodOrders.cancelByResident(userId,orderId,19_199L,order.getUpdatedAt()));

        assertEquals(HttpStatus.CONFLICT,exception.getStatusCode());
        assertEquals(FoodOrder.Status.READY_FOR_PICKUP,order.getStatus());
        verify(refunds,never()).refundForCancellation(any(),any(),org.mockito.ArgumentMatchers.anyLong(),any());
    }

    @Test
    void confirmedReadyCancellationRequestsOnlyTheQuotedPartialRefundAndCannotRepeat() {
        UUID userId=UUID.randomUUID(), orderId=UUID.randomUUID(), society=UUID.randomUUID();
        FoodOrder order=readyOrder(userId,society,FoodOrder.PaymentMethod.RAZORPAY);
        org.springframework.test.util.ReflectionTestUtils.setField(order,"id",orderId);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(cancellationPolicy.quote(eq(order),any())).thenReturn(new CancellationPolicy.Quote(true,19_200,4_800,80,
            "Ready for pickup",null,"v1"));

        FoodOrder cancelled=foodOrders.cancelByResident(userId,orderId,19_200L,order.getUpdatedAt());
        assertEquals(FoodOrder.Status.CANCELLED,cancelled.getStatus());
        assertEquals(19_200,cancelled.getCancellationChargePaise());
        assertEquals(4_800,cancelled.getCancellationRefundPaise());
        verify(refunds).refundForCancellation(userId,orderId,4_800,"Resident cancellation: Ready for pickup");

        when(cancellationPolicy.quote(eq(order),any())).thenReturn(new CancellationPolicy.Quote(false,0,0,0,
            "This order can no longer be cancelled.",null,null));
        assertThrows(ResponseStatusException.class,()->foodOrders.cancelByResident(userId,orderId,19_200L,order.getUpdatedAt()));
        verify(refunds,times(1)).refundForCancellation(any(),any(),org.mockito.ArgumentMatchers.anyLong(),any());
    }

    @Test
    void cashCancellationRecordsAssessmentWithoutCallingRefundProvider() {
        UUID userId=UUID.randomUUID(), orderId=UUID.randomUUID(), society=UUID.randomUUID();
        FoodOrder order=readyOrder(userId,society,FoodOrder.PaymentMethod.CASH_ON_PICKUP);
        org.springframework.test.util.ReflectionTestUtils.setField(order,"id",orderId);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(cancellationPolicy.quote(eq(order),any())).thenReturn(new CancellationPolicy.Quote(true,19_200,0,80,
            "Ready for pickup",null,"v1"));

        foodOrders.cancelByResident(userId,orderId,19_200L,order.getUpdatedAt());

        verify(cashAssessments).save(any(CashCancellationAssessment.class));
        verify(refunds,never()).refundForCancellation(any(),any(),org.mockito.ArgumentMatchers.anyLong(),any());
    }

    @Test
    void chefCancellationWaivesCustomerFeeAndRequestsFullCapturedRefund() {
        UUID chefUser=UUID.randomUUID(), orderId=UUID.randomUUID(), society=UUID.randomUUID();
        FoodOrder order=readyOrder(UUID.randomUUID(),society,FoodOrder.PaymentMethod.RAZORPAY);
        org.springframework.test.util.ReflectionTestUtils.setField(order,"id",orderId);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(chefs.requireOwnedActiveChef(chefUser)).thenReturn(order.getChef());

        FoodOrder cancelled=foodOrders.cancelByChef(chefUser,orderId,"Kitchen unavailable");

        assertEquals(FoodOrder.Status.CANCELLED,cancelled.getStatus());
        assertEquals(0,cancelled.getCancellationChargePaise());
        assertEquals(24_000,cancelled.getCancellationRefundPaise());
        verify(refunds).refundForCancelledOrder(chefUser,order,"Kitchen unavailable");
        verify(refunds,never()).refundForCancellation(any(),any(),org.mockito.ArgumentMatchers.anyLong(),any());
    }

    private FoodOrder readyOrder(UUID userId,UUID society,FoodOrder.PaymentMethod method){
        Chef chef=new Chef(UUID.randomUUID(),society,"Chef",null,"Home cooking","Indian","Meals","Lobby");
        org.springframework.test.util.ReflectionTestUtils.setField(chef,"id",UUID.randomUUID());
        Listing listing=new Listing(chef,"Meal","Fresh",24_000,3,"Lobby");
        listing.setStatus(Listing.Status.ACTIVE);
        FoodOrder order=new FoodOrder(userId,listing,1,"A-101",method);
        if(method==FoodOrder.PaymentMethod.RAZORPAY)order.markPaid();
        order.applyCancellationPolicy(new CancellationPolicy.Snapshot("v1",5,25,80));
        order.transitionTo(FoodOrder.Status.ACCEPTED);
        order.transitionTo(FoodOrder.Status.PREPARING);
        order.transitionTo(FoodOrder.Status.READY_FOR_PICKUP);
        return order;
    }
}
