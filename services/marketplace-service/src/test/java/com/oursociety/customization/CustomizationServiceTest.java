package com.oursociety.customization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CustomizationServiceTest {
    JdbcTemplate jdbc;ListingRepository listings;ChefService chefs;IdentityClient identity;CustomizationService service;
    @BeforeEach void setup(){jdbc=mock(JdbcTemplate.class);listings=mock(ListingRepository.class);chefs=mock(ChefService.class);identity=mock(IdentityClient.class);service=new CustomizationService(jdbc,listings,chefs,identity,new ObjectMapper());}

    @Test void orderQuoteUsesServerOptionPriceAndSerializesAnImmutableSnapshot(){
        UUID user=UUID.randomUUID(),listingId=UUID.randomUUID(),society=UUID.randomUUID(),optionId=UUID.randomUUID();
        Listing listing=mock(Listing.class);when(listing.getId()).thenReturn(listingId);when(listing.getSocietyId()).thenReturn(society);when(listing.getPricePaise()).thenReturn(10000);
        var group=new CustomizationService.GroupView(UUID.randomUUID(),"Size",true,1,1,false,List.of(new CustomizationService.OptionView(optionId,"Large",2500)));
        when(identity.requireActiveMembership(user,society)).thenReturn(new IdentityClient.ActiveMembership(user,society,"A-1",true));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(listingId.toString()))).thenReturn(List.of(group));

        var quote=service.quote(user,listing,List.of(optionId),"Less chilli");

        assertThat(quote.unitPricePaise()).isEqualTo(12500);
        assertThat(quote.specialInstructions()).isEqualTo("Less chilli");
        assertThat(quote.snapshot()).contains("Large").contains("2500");
        verify(jdbc,never()).update(anyString(),any(Object[].class));
    }

    @Test void rejectsSelectionsThatAreNotConfiguredOnTheListing(){
        UUID user=UUID.randomUUID(),listingId=UUID.randomUUID(),society=UUID.randomUUID();Listing listing=mock(Listing.class);
        when(listing.getId()).thenReturn(listingId);when(listing.getSocietyId()).thenReturn(society);when(listing.getPricePaise()).thenReturn(10000);
        when(identity.requireActiveMembership(user,society)).thenReturn(new IdentityClient.ActiveMembership(user,society,"A-1",true));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(listingId.toString()))).thenReturn(List.of());

        assertThatThrownBy(()->service.quote(user,listing,List.of(UUID.randomUUID()),null))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
