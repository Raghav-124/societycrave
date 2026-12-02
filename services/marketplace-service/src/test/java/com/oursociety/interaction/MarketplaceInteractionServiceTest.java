package com.oursociety.interaction;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefRepository;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.ListingRepository;
import com.oursociety.listing.Listing;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.payment.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;
import java.sql.ResultSet;
import java.sql.Timestamp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;
import java.time.Instant;
import java.util.List;

class MarketplaceInteractionServiceTest {
    private JdbcTemplate jdbc;
    private FoodOrderRepository orders;
    private ChefService chefs;
    private ChefRepository chefRepository;
    private ListingRepository listings;
    private IdentityClient identity;
    private NotificationService notifications;
    private MarketplaceInteractionService service;

    @BeforeEach void setup(){
        jdbc=mock(JdbcTemplate.class);orders=mock(FoodOrderRepository.class);chefs=mock(ChefService.class);
        identity=mock(IdentityClient.class);notifications=mock(NotificationService.class);
        chefRepository=mock(ChefRepository.class);listings=mock(ListingRepository.class);
        service=new MarketplaceInteractionService(jdbc,orders,chefs,chefRepository,listings,
            identity,mock(PaymentService.class),notifications,"test-only-signing-key");
    }

    @Test void residentChefCannotFavouriteTheirOwnListingOrChefProfile(){
        UUID user=UUID.randomUUID(),society=UUID.randomUUID(),listingId=UUID.randomUUID(),chefId=UUID.randomUUID();
        Chef ownChef=new Chef(user,society,"My Kitchen",null,"Bio","Indian","Meals","Lobby");
        org.springframework.test.util.ReflectionTestUtils.setField(ownChef,"id",chefId);
        Listing ownListing=new Listing(ownChef,"My meal","Fresh",1000,2,"Lobby");
        when(listings.findById(listingId)).thenReturn(Optional.of(ownListing));
        when(chefRepository.findById(chefId)).thenReturn(Optional.of(ownChef));
        when(identity.requireActiveMembership(user,society)).thenReturn(new IdentityClient.ActiveMembership(user,society,"A-1",true));

        assertThatThrownBy(()->service.favouriteListing(user,listingId,true))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        assertThatThrownBy(()->service.favouriteChef(user,chefId,true))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        verifyNoInteractions(jdbc);
    }

    @Test void residentParticipantCanSendEscapedAtTheUiMessageAndCreatesChefNotification(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID(),chefUser=UUID.randomUUID();
        FoodOrder order=mock(FoodOrder.class);Chef chef=mock(Chef.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));when(order.getResidentUserId()).thenReturn(resident);
        when(order.getSocietyId()).thenReturn(society);when(order.getChef()).thenReturn(chef);when(chef.getUserId()).thenReturn(chefUser);
        when(order.getListingTitleSnapshot()).thenReturn("Paneer bowl");
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"B-1",true));

        var message=service.sendMessage(resident,orderId,"  <script>alert(1)</script>  ");

        assertThat(message.body()).isEqualTo("<script>alert(1)</script>");
        verify(jdbc).update(contains("INSERT INTO societycrave_chat_messages"),any(),eq(orderId.toString()),eq(resident.toString()),
            eq("<script>alert(1)</script>"),any());
        verify(notifications).create(eq(chefUser),startsWith("chat:"),eq("CHAT_MESSAGE"),anyString(),anyString(),eq("ORDER"),eq(orderId));
    }

    @Test void orderIdorDoesNotAllowAThirdUserToReadOrWriteMessages(){
        UUID actor=UUID.randomUUID(),orderId=UUID.randomUUID();FoodOrder order=mock(FoodOrder.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));when(order.getResidentUserId()).thenReturn(UUID.randomUUID());
        when(chefs.requireOwnedActiveChef(actor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));

        assertThatThrownBy(()->service.sendMessage(actor,orderId,"hello"))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(jdbc,notifications);
    }

    @Test void rejectsOutOfRangeReviewAndUnboundedHistoryRequestsBeforeDatabaseAccess(){
        assertThatThrownBy(()->service.createReview(UUID.randomUUID(),UUID.randomUUID(),6,"bad rating"))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(()->service.notifications(UUID.randomUUID(),0,51))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(jdbc,orders);
    }

    @Test void ineligibleOrderCannotSubmitAReview(){
        UUID user=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID();FoodOrder order=mock(FoodOrder.class);Chef chef=mock(Chef.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));when(order.getResidentUserId()).thenReturn(user);
        when(order.getSocietyId()).thenReturn(society);when(order.getStatus()).thenReturn(FoodOrder.Status.READY_FOR_PICKUP);
        when(order.getChef()).thenReturn(chef);when(chef.getUserId()).thenReturn(UUID.randomUUID());
        when(identity.requireActiveMembership(user,society)).thenReturn(new IdentityClient.ActiveMembership(user,society,"B-1",true));
        assertThatThrownBy(()->service.createReview(user,orderId,5,"Good"))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        verifyNoInteractions(jdbc);
    }

    @Test void notificationReadCannotBeUsedToProbeOrChangeAnotherRecipientsRow(){
        UUID actor=UUID.randomUUID(),notice=UUID.randomUUID();
        when(jdbc.update(contains("WHERE id=? AND recipient_user_id=?"),any(Object[].class))).thenReturn(0);
        when(jdbc.queryForObject(contains("recipient_user_id=?"),eq(Integer.class),eq(notice.toString()),eq(actor.toString())))
            .thenReturn(0);
        assertThatThrownBy(()->service.markNotificationRead(actor,notice))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
        verify(jdbc).update(contains("recipient_user_id=?"),any(Object[].class));
    }

    @Test void pickupCodeIsReturnedOnceAndOnlyItsHmacIsWrittenToStorage(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID();
        FoodOrder order=mock(FoodOrder.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(resident);when(order.getSocietyId()).thenReturn(society);
        when(order.getStatus()).thenReturn(FoodOrder.Status.READY_FOR_PICKUP);
        when(order.getPaymentMethod()).thenReturn(FoodOrder.PaymentMethod.RAZORPAY);
        when(order.getPaymentStatus()).thenReturn(FoodOrder.PaymentStatus.PAID);
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"A-1",true));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(orderId.toString()))).thenReturn(List.of());

        var issued=service.issuePickupCode(resident,orderId);

        assertThat(issued.code()).matches("[0-9]{6}");
        assertThat(issued.expiresAt()).isAfter(Instant.now());
        ArgumentCaptor<Object[]> bindings=ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("INSERT INTO societycrave_pickup_verifications"),bindings.capture());
        Object[] values=bindings.getValue();
        assertThat(values[1].toString()).matches("[0-9a-f]{64}").isNotEqualTo(issued.code());
    }

    @Test void invalidPickupAttemptsArePersistedEvenThoughVerificationReturnsAnError() throws Exception {
        UUID chefUser=UUID.randomUUID(),chefId=UUID.randomUUID(),orderId=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(chefId);
        Chef chef=mock(Chef.class);when(chef.getId()).thenReturn(chefId);
        when(chefs.requireOwnedActiveChef(chefUser)).thenReturn(chef);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        stubPickupRow(orderId,Instant.now().plusSeconds(60),0,false);

        assertThatThrownBy(()->service.verifyPickupCode(chefUser,orderId,"000000"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(jdbc).update(contains("SET attempts=attempts+1"),any(),eq(orderId.toString()));
        var transaction=MarketplaceInteractionService.class
            .getMethod("verifyPickupCode",UUID.class,UUID.class,String.class)
            .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction.noRollbackFor()).anyMatch(type->type.getSimpleName().equals("InvalidPickupCodeException"));
    }

    @Test void activePickupCodeCannotBeRegeneratedBeforeExpiry(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(UUID.randomUUID());
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(resident);when(order.getSocietyId()).thenReturn(society);
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"A-1",true));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(orderId.toString()))).thenReturn(List.of(Instant.now().plusSeconds(600)));

        assertThatThrownBy(()->service.issuePickupCode(resident,orderId))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(jdbc,never()).update(contains("INSERT INTO societycrave_pickup_verifications"),any(Object[].class));
    }

    @Test void expiredPickupCodeCanBeRegeneratedWithAttemptsResetAndGenerationIncremented(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(UUID.randomUUID());
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(resident);when(order.getSocietyId()).thenReturn(society);
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"A-1",true));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(orderId.toString()))).thenReturn(List.of(Instant.now().minusSeconds(1)));

        service.issuePickupCode(resident,orderId);

        verify(jdbc).update(contains("attempts=0,generation=generation+1"),any(Object[].class));
    }

    @Test void verifiedPickupCodeCannotBeReplayed(){
        UUID chefUser=UUID.randomUUID(),chefId=UUID.randomUUID(),orderId=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(chefId);
        Chef chef=mock(Chef.class);when(chef.getId()).thenReturn(chefId);
        when(chefs.requireOwnedActiveChef(chefUser)).thenReturn(chef);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        stubPickupRow(orderId,Instant.now().plusSeconds(60),0,true);

        assertThatThrownBy(()->service.verifyPickupCode(chefUser,orderId,"123456"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(jdbc,never()).update(contains("SET verified_at="),any(),any(),eq(orderId.toString()));
    }

    @Test void expiredPickupCodeIsRejectedWithoutCompletingTheOrder(){
        UUID chefUser=UUID.randomUUID(),chefId=UUID.randomUUID(),orderId=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(chefId);
        Chef chef=mock(Chef.class);when(chef.getId()).thenReturn(chefId);
        when(chefs.requireOwnedActiveChef(chefUser)).thenReturn(chef);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        stubPickupRow(orderId,Instant.now().minusSeconds(1),0,false);

        assertThatThrownBy(()->service.verifyPickupCode(chefUser,orderId,"123456"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(jdbc,never()).update(contains("SET attempts=attempts+1"),any(),eq(orderId.toString()));
    }

    @Test void fifthFailedPickupAttemptLocksTheCurrentCode(){
        UUID chefUser=UUID.randomUUID(),chefId=UUID.randomUUID(),orderId=UUID.randomUUID();
        FoodOrder order=readyOnlineOrder(chefId);
        Chef chef=mock(Chef.class);when(chef.getId()).thenReturn(chefId);
        when(chefs.requireOwnedActiveChef(chefUser)).thenReturn(chef);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        stubPickupRow(orderId,Instant.now().plusSeconds(60),5,false);

        assertThatThrownBy(()->service.verifyPickupCode(chefUser,orderId,"123456"))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(jdbc,never()).update(contains("SET attempts=attempts+1"),any(),eq(orderId.toString()));
    }

    @Test void pickupCodeCannotBeIssuedToAUserOutsideTheOrder(){
        UUID actor=UUID.randomUUID(),orderId=UUID.randomUUID();FoodOrder order=mock(FoodOrder.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));
        when(order.getResidentUserId()).thenReturn(UUID.randomUUID());
        when(chefs.requireOwnedActiveChef(actor)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
        assertThatThrownBy(()->service.issuePickupCode(actor,orderId))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(jdbc,notifications);
    }

    @Test void fulfilledOrderResidentCanCreateExactlyOneVerifiedOrderReview(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID(),chefId=UUID.randomUUID(),chefUser=UUID.randomUUID(),listingId=UUID.randomUUID();
        FoodOrder order=mock(FoodOrder.class);Chef chef=mock(Chef.class);Listing listing=mock(Listing.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));when(order.getResidentUserId()).thenReturn(resident);
        when(order.getSocietyId()).thenReturn(society);when(order.getStatus()).thenReturn(FoodOrder.Status.FULFILLED);
        when(order.getChef()).thenReturn(chef);when(chef.getId()).thenReturn(chefId);when(chef.getUserId()).thenReturn(chefUser);
        when(order.getListing()).thenReturn(listing);when(listing.getId()).thenReturn(listingId);
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"A-1",true));
        var review=service.createReview(resident,orderId,5,"Fresh and delicious");
        assertThat(review.orderId()).isEqualTo(orderId);assertThat(review.rating()).isEqualTo(5);
        verify(jdbc).update(contains("INSERT INTO societycrave_reviews"),any(Object[].class));
    }

    @Test void databaseOrderConstraintTurnsConcurrentDuplicateReviewsIntoConflict(){
        UUID resident=UUID.randomUUID(),orderId=UUID.randomUUID(),society=UUID.randomUUID();FoodOrder order=mock(FoodOrder.class);Chef chef=mock(Chef.class);Listing listing=mock(Listing.class);
        when(orders.findDetailedById(orderId)).thenReturn(Optional.of(order));when(order.getResidentUserId()).thenReturn(resident);
        when(order.getSocietyId()).thenReturn(society);when(order.getStatus()).thenReturn(FoodOrder.Status.FULFILLED);
        when(order.getChef()).thenReturn(chef);when(chef.getUserId()).thenReturn(UUID.randomUUID());when(chef.getId()).thenReturn(UUID.randomUUID());
        when(order.getListing()).thenReturn(listing);when(listing.getId()).thenReturn(UUID.randomUUID());
        when(identity.requireActiveMembership(resident,society)).thenReturn(new IdentityClient.ActiveMembership(resident,society,"A-1",true));
        when(jdbc.update(contains("INSERT INTO societycrave_reviews"),any(Object[].class))).thenThrow(new org.springframework.dao.DuplicateKeyException("unique order review"));
        assertThatThrownBy(()->service.createReview(resident,orderId,4,null)).isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private FoodOrder readyOnlineOrder(UUID chefId){
        FoodOrder order=mock(FoodOrder.class);Chef chef=mock(Chef.class);when(chef.getId()).thenReturn(chefId);
        when(order.getChef()).thenReturn(chef);when(order.getStatus()).thenReturn(FoodOrder.Status.READY_FOR_PICKUP);
        when(order.getPaymentMethod()).thenReturn(FoodOrder.PaymentMethod.RAZORPAY);
        when(order.getPaymentStatus()).thenReturn(FoodOrder.PaymentStatus.PAID);return order;
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private void stubPickupRow(UUID orderId,Instant expiresAt,int attempts,boolean verified){
        when(jdbc.query(contains("SELECT code_hmac"),any(RowMapper.class),eq(orderId.toString()))).thenAnswer(invocation->{
            RowMapper mapper=invocation.getArgument(1);ResultSet rs=mock(ResultSet.class);
            when(rs.getString("code_hmac")).thenReturn("0".repeat(64));
            when(rs.getTimestamp("expires_at")).thenReturn(Timestamp.from(expiresAt));
            when(rs.getInt("attempts")).thenReturn(attempts);
            when(rs.getTimestamp("verified_at")).thenReturn(verified?Timestamp.from(Instant.now()):null);
            return List.of(mapper.mapRow(rs,0));
        });
    }
}
