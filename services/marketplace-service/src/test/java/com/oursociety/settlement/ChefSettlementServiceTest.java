package com.oursociety.settlement;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.listing.Listing;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.order.CancellationPolicy;
import com.oursociety.payment.RefundService;
import com.oursociety.payment.RefundRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ChefSettlementServiceTest {
    private ChefSettlementRepository settlements;
    private FoodOrderRepository orders;
    private ChefSettlementService service;
    private UUID orderId;
    private FoodOrder order;

    @BeforeEach
    void setUp() {
        settlements = mock(ChefSettlementRepository.class);
        orders = mock(FoodOrderRepository.class);
        service = new ChefSettlementService(settlements, orders, mock(ChefService.class));
        orderId = UUID.randomUUID();
        Chef chef = new Chef(UUID.randomUUID(), UUID.randomUUID(), "Chef", null, "Bio", "Indian", "Meals", "Lobby");
        Listing listing = new Listing(chef, "Meal", "Fresh", 1500, 3, "Lobby");
        order = new FoodOrder(UUID.randomUUID(), listing, 2, "A-1", FoodOrder.PaymentMethod.CASH_ON_PICKUP);
        ReflectionTestUtils.setField(order, "id", orderId);
        order.markCashCollected();
        order.transitionTo(FoodOrder.Status.FULFILLED);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
    }

    @Test
    void refusesSettlementForUnfulfilledOrder() {
        order.transitionTo(FoodOrder.Status.CANCELLED);
        assertThatThrownBy(() -> service.record(UUID.randomUUID(), orderId, "bank-reference", "recorded manually"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        verify(settlements, never()).saveAndFlush(any());
    }

    @Test
    void preventsDuplicateSettlementForAnOrder() {
        when(settlements.existsByOrderId(orderId)).thenReturn(true);
        assertThatThrownBy(() -> service.record(UUID.randomUUID(), orderId, "bank-reference", "recorded manually"))
            .isInstanceOf(ResponseStatusException.class);
        verify(settlements, never()).saveAndFlush(any());
    }

    @Test void includesOnlyReconciledRetainedOnlineCancellationAmountInChefEarnings(){
        var listing=order.getListing();
        order=new FoodOrder(UUID.randomUUID(),listing,2,"A-1",FoodOrder.PaymentMethod.RAZORPAY,12_000,"[]",null);
        ReflectionTestUtils.setField(order,"id",orderId);
        UUID chefUser=order.getChef().getUserId();
        order.applyCancellationPolicy(new CancellationPolicy.Snapshot("v1",5,25,80));
        order.markPaid();
        order.cancel(UUID.randomUUID(),"resident cancellation",19_200,4_800);
        ChefService chefService=mock(ChefService.class);RefundService refunds=mock(RefundService.class);
        when(chefService.requireOwnedActiveChef(chefUser)).thenReturn(order.getChef());
        when(orders.findAllByChefOrderByCreatedAtDesc(order.getChef())).thenReturn(List.of(order));
        when(settlements.sumSettled(chefUser)).thenReturn(0L);
        when(settlements.findAllByChefUserIdOrderByRecordedAtDesc(chefUser)).thenReturn(List.of());
        RefundRecord processed=mock(RefundRecord.class);
        when(processed.getStatus()).thenReturn(RefundRecord.Status.PROCESSED);
        when(processed.getAmountPaise()).thenReturn(4_800L);
        when(refunds.forOrder(orderId)).thenReturn(List.of(processed));
        service=new ChefSettlementService(settlements,orders,chefService,refunds);

        var earnings=service.earnings(chefUser);

        org.assertj.core.api.Assertions.assertThat(earnings.eligiblePaise()).isEqualTo(19_200);
        when(processed.getStatus()).thenReturn(RefundRecord.Status.PENDING);
        org.assertj.core.api.Assertions.assertThat(service.earnings(chefUser).eligiblePaise()).isZero();
    }
}
