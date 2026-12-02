package com.oursociety.payment;

import com.oursociety.chef.Chef;
import com.oursociety.listing.Listing;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefundServiceTest {
    RefundRecordRepository records; PaymentRepository payments; FoodOrderRepository orders; PaymentGateway gateway;
    RefundService service; UUID orderId; UUID admin; FoodOrder order; Payment payment;
    AtomicReference<RefundRecord> stored;
    @BeforeEach void setUp(){
        records=mock(RefundRecordRepository.class);payments=mock(PaymentRepository.class);orders=mock(FoodOrderRepository.class);gateway=mock(PaymentGateway.class);
        service=new RefundService(records,payments,orders,gateway);orderId=UUID.randomUUID();admin=UUID.randomUUID();
        stored=new AtomicReference<>();
        Chef chef=new Chef(UUID.randomUUID(),UUID.randomUUID(),"Chef",null,"Bio","Indian","Meals","Lobby");
        Listing listing=new Listing(chef,"Meal","Fresh",1000,4,"Lobby");order=new FoodOrder(UUID.randomUUID(),listing,2,"A-1",FoodOrder.PaymentMethod.RAZORPAY);
        ReflectionTestUtils.setField(order,"id",orderId);order.cancel(UUID.randomUUID(),"test cancellation");
        payment=new Payment(order,Payment.Provider.RAZORPAY,"order_test",2000,Payment.Status.CREATED);payment.capture("pay_test",true);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));when(payments.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(payment));
        when(records.sumReservedForOrder(eq(orderId),any())).thenReturn(0L);
        when(records.saveAndFlush(any())).thenAnswer(call->{RefundRecord record=call.getArgument(0);ReflectionTestUtils.setField(record,"id",UUID.randomUUID());stored.set(record);return record;});
        when(records.findById(any())).thenAnswer(call->Optional.ofNullable(stored.get()).filter(r->r.getId().equals(call.getArgument(0))));
        when(records.findByIdForUpdate(any())).thenAnswer(call->Optional.ofNullable(stored.get()).filter(r->r.getId().equals(call.getArgument(0))));
        when(records.save(any())).thenAnswer(call->{RefundRecord record=call.getArgument(0);stored.set(record);return record;});
        when(gateway.requestRefund("pay_test",500,"stable-refund-key")).thenReturn(new PaymentGateway.RefundResponse("rfnd_test",500,"INR","pending"));
    }
    @Test void storesProviderPendingInsteadOfClaimingRefundSuccess(){
        when(records.findByKeyForUpdate("stable-refund-key")).thenReturn(Optional.empty());
        RefundRecord record=service.requestAdminRefund(admin,orderId,500,"approved refund","stable-refund-key");
        assertThat(record.getStatus()).isEqualTo(RefundRecord.Status.PENDING);
        assertThat(record.getProviderRefundId()).isEqualTo("rfnd_test");
        assertThat(record.getStatus()).isNotEqualTo(RefundRecord.Status.PROCESSED);
    }

    @Test void cancellationRefundPersistsOnlyTheEligiblePartialAmountWithAStableKey(){
        String key="sc-cancel-"+orderId;
        when(records.findByKeyForUpdate(key)).thenAnswer(call -> Optional.ofNullable(stored.get())
            .filter(record -> record.getIdempotencyKey().equals(key)));
        when(gateway.requestRefund("pay_test",500,key)).thenReturn(new PaymentGateway.RefundResponse("rfnd_cancel",500,"INR","pending"));

        RefundRecord first=service.refundForCancellation(admin,orderId,500,"ready order partial refund");
        RefundRecord second=service.refundForCancellation(admin,orderId,500,"retry same cancellation");

        assertThat(first.getAmountPaise()).isEqualTo(500);
        assertThat(second).isSameAs(first);
        verify(gateway,times(1)).requestRefund("pay_test",500,key);
    }
    @Test void rejectsRefundLargerThanCapturedAmount(){
        assertThatThrownBy(()->service.requestAdminRefund(admin,orderId,2001,"excess","stable-refund-key"))
            .isInstanceOf(ResponseStatusException.class).extracting(ex->((ResponseStatusException)ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(gateway,never()).requestRefund(any(),anyLong(),any());
    }
    @Test void requiresOrderCancellationBeforeAdminRefund(){
        order.transitionTo(FoodOrder.Status.FULFILLED);
        assertThatThrownBy(()->service.requestAdminRefund(admin,orderId,500,"not eligible","stable-refund-key"))
            .isInstanceOf(ResponseStatusException.class);
        verify(gateway,never()).requestRefund(any(),anyLong(),any());
    }

    @Test void returnsExistingRefundForTheSameIdempotencyKeyWithoutSubmittingTwice(){
        RefundRecord existing=new RefundRecord(payment,orderId,admin,500,"approved refund","stable-refund-key");
        ReflectionTestUtils.setField(existing,"id",UUID.randomUUID());
        existing.applyProviderResult("rfnd_test",RefundRecord.Status.PENDING);
        when(records.findByKeyForUpdate("stable-refund-key")).thenReturn(Optional.of(existing));
        when(records.findById(existing.getId())).thenReturn(Optional.of(existing));

        RefundRecord returned=service.requestAdminRefund(admin,orderId,500,"approved refund","stable-refund-key");

        assertThat(returned).isSameAs(existing);
        verify(gateway,never()).requestRefund(any(),anyLong(),any());
    }

    @Test void rejectsSubRupeeRefundsAndMalformedIdempotencyKeys(){
        assertThatThrownBy(()->service.requestAdminRefund(admin,orderId,99,"tiny refund","stable-refund-key"))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.requestAdminRefund(admin,orderId,500,"refund","bad key"))
            .isInstanceOf(ResponseStatusException.class);
        verify(gateway,never()).requestRefund(any(),anyLong(),any());
    }

    @Test void retriesUnknownRefundWithItsPersistedIdempotencyKey(){
        RefundRecord existing=new RefundRecord(payment,orderId,admin,500,"approved refund","stable-refund-key");
        UUID refundId=UUID.randomUUID();ReflectionTestUtils.setField(existing,"id",refundId);
        existing.applyProviderResult(null,RefundRecord.Status.SUBMISSION_UNKNOWN);stored.set(existing);
        when(records.findByIdForUpdate(refundId)).thenReturn(Optional.of(existing));
        when(records.findById(refundId)).thenReturn(Optional.of(existing));

        RefundRecord retried=service.retryAdminRefund(refundId);

        assertThat(retried.getStatus()).isEqualTo(RefundRecord.Status.PENDING);
        verify(gateway).requestRefund("pay_test",500,"stable-refund-key");
    }
}
