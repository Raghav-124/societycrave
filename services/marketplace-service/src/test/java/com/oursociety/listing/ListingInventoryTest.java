package com.oursociety.listing;

import com.oursociety.chef.Chef;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ListingInventoryTest {
    @Test
    void keepsCommittedPortionsSafeWhenAvailableInventoryIsEdited() {
        Chef chef = new Chef(UUID.randomUUID(), UUID.randomUUID(), "Chef", null, "Bio", "Indian", "Lunch", "Lobby");
        Listing listing = new Listing(chef, "Thali", "Fresh", 1200, 10, "Lobby");

        listing.reserve(4);
        listing.update("Thali", "Fresh", 1200, 2, "Lobby");

        assertThat(listing.getReservedQuantity()).isEqualTo(4);
        assertThat(listing.getAvailableQuantity()).isEqualTo(2);

        listing.releaseReserved(4);
        assertThat(listing.getAvailableQuantity()).isEqualTo(6);
    }

    @Test
    void rejectsAnOrderThatExceedsRemainingInventory() {
        Chef chef = new Chef(UUID.randomUUID(), UUID.randomUUID(), "Chef", null, "Bio", "Indian", "Lunch", "Lobby");
        Listing listing = new Listing(chef, "Thali", "Fresh", 1200, 2, "Lobby");

        assertThatThrownBy(() -> listing.reserve(3)).isInstanceOf(IllegalStateException.class);
    }
}
