package com.oursociety.admin;

import com.oursociety.interaction.MarketplaceInteractionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Exposes bounded pickup verification diagnostics to the existing marketplace-admin security rule. */
@RestController
@RequestMapping("/api/admin/marketplace/pickup-verifications")
public class MarketplacePickupAdminController {
    private final MarketplaceInteractionService interactions;

    public MarketplacePickupAdminController(MarketplaceInteractionService interactions) {
        this.interactions = interactions;
    }

    @GetMapping
    Object operations(@RequestParam(defaultValue = "0") int page,
                      @RequestParam(defaultValue = "50") int size) {
        return interactions.pickupOperations(page, size);
    }
}
