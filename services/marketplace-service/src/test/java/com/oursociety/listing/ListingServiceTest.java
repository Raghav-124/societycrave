package com.oursociety.listing;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.order.FoodOrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListingServiceTest {
    private final ListingRepository listings = mock(ListingRepository.class);
    private final ChefService chefs = mock(ChefService.class);
    private final IdentityClient identity = mock(IdentityClient.class);
    private final FoodOrderRepository orders = mock(FoodOrderRepository.class);
    private final ListingService service = new ListingService(listings, chefs, identity, orders);

    @Test
    void photoOwnershipCheckUsesWritableTransactionForPessimisticListingLock() throws Exception {
        // MySQL rejects SELECT ... FOR UPDATE when the caller has marked the transaction read-only.
        Transactional transaction = ListingService.class
            .getMethod("requireOwnedForPhoto", UUID.class, UUID.class)
            .getAnnotation(Transactional.class);

        org.junit.jupiter.api.Assertions.assertNotNull(transaction);
        org.junit.jupiter.api.Assertions.assertFalse(transaction.readOnly());
    }

    @Test
    void residentDiscoveryOmitsTheAuthenticatedChefsOwnListings() {
        UUID userId = UUID.randomUUID();
        UUID societyId = UUID.randomUUID();
        Chef ownChef = new Chef(userId, societyId, "My Kitchen", null, "Bio", "Indian", "Meals", "Lobby");
        Chef neighbour = new Chef(UUID.randomUUID(), societyId, "Neighbour", null, "Bio", "Indian", "Meals", "Lobby");
        Listing own = new Listing(ownChef, "My meal", "Home cooked", 1000, 2, "Lobby");
        Listing other = new Listing(neighbour, "Neighbour meal", "Home cooked", 1200, 2, "Lobby");
        own.setStatus(Listing.Status.ACTIVE);
        other.setStatus(Listing.Status.ACTIVE);
        when(listings.findAllBySocietyIdAndStatus(societyId, Listing.Status.ACTIVE)).thenReturn(java.util.List.of(own, other));

        var visible = service.discover(userId, societyId);

        assertEquals(java.util.List.of(other), visible);
        verify(identity).requireActiveMembership(userId, societyId);
    }

    @Test
    void deletesOnlyAnInactiveListingWithoutOrderHistory() {
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        Chef chef = chef(userId);
        Listing listing = new Listing(chef, "Meal", "Fresh", 1000, 4, "Lobby");
        listing.setStatus(Listing.Status.INACTIVE);
        when(chefs.requireOwnedActiveChef(userId)).thenReturn(chef);
        when(listings.findByIdForUpdate(listingId)).thenReturn(Optional.of(listing));
        when(orders.existsByListing_Id(listingId)).thenReturn(false);

        service.deleteUnused(userId, listingId);

        verify(listings).delete(listing);
    }

    @Test
    void preservesListingsReferencedByOrders() {
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        Chef chef = chef(userId);
        Listing listing = new Listing(chef, "Meal", "Fresh", 1000, 4, "Lobby");
        listing.setStatus(Listing.Status.INACTIVE);
        when(chefs.requireOwnedActiveChef(userId)).thenReturn(chef);
        when(listings.findByIdForUpdate(listingId)).thenReturn(Optional.of(listing));
        when(orders.existsByListing_Id(listingId)).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> service.deleteUnused(userId, listingId));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(listings, never()).delete(listing); // preserve historical listings
    }

    @Test
    void requiresDeactivationBeforeDeletion() {
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        Chef chef = chef(userId);
        Listing listing = new Listing(chef, "Meal", "Fresh", 1000, 4, "Lobby");
        listing.setStatus(Listing.Status.ACTIVE);
        when(chefs.requireOwnedActiveChef(userId)).thenReturn(chef);
        when(listings.findByIdForUpdate(listingId)).thenReturn(Optional.of(listing));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> service.deleteUnused(userId, listingId));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(orders, never()).existsByListing_Id(listingId);
    }

    private static Chef chef(UUID userId) {
        Chef chef = new Chef(userId, UUID.randomUUID(), "Chef", null, "Bio", "Indian", "Meals", "Lobby");
        try {
            var id = Chef.class.getDeclaredField("id");
            id.setAccessible(true);
            id.set(chef, UUID.randomUUID());
            return chef;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to set test chef identifier", exception);
        }
    }
}
