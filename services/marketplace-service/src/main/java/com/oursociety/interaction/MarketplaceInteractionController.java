package com.oursociety.interaction;

import com.oursociety.order.FoodOrderController;
import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Authenticated REST boundary for chat, inbox events, verified reviews, favourites and pickup verification. */
@RestController
public class MarketplaceInteractionController {
    private final MarketplaceInteractionService interactions;
    private final CurrentUserService currentUser;

    public MarketplaceInteractionController(MarketplaceInteractionService interactions,CurrentUserService currentUser){
        this.interactions=interactions;this.currentUser=currentUser;
    }

    @GetMapping("/api/conversations")
    List<MarketplaceInteractionService.ConversationView> conversations(Authentication auth){return interactions.conversations(currentUser.requireUserId(auth));}

    @GetMapping("/api/orders/{orderId}/messages")
    MarketplaceInteractionService.PageResult<MarketplaceInteractionService.MessageView> messages(Authentication auth,
            @PathVariable UUID orderId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
        return interactions.messages(currentUser.requireUserId(auth),orderId,page,size);
    }

    @PostMapping("/api/orders/{orderId}/messages")
    MarketplaceInteractionService.MessageView send(Authentication auth,@PathVariable UUID orderId,@Valid @RequestBody MessageRequest request){
        return interactions.sendMessage(currentUser.requireUserId(auth),orderId,request.body());
    }

    @GetMapping("/api/notifications")
    MarketplaceInteractionService.PageResult<MarketplaceInteractionService.NotificationView> notifications(Authentication auth,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
        return interactions.notifications(currentUser.requireUserId(auth),page,size);
    }

    @GetMapping("/api/notifications/unread-count")
    UnreadCount unread(Authentication auth){return new UnreadCount(interactions.unreadNotifications(currentUser.requireUserId(auth)));}

    @PatchMapping("/api/notifications/{id}/read")
    void markRead(Authentication auth,@PathVariable UUID id){interactions.markNotificationRead(currentUser.requireUserId(auth),id);}

    @PostMapping("/api/notifications/read-all")
    void markAllRead(Authentication auth){interactions.markAllNotificationsRead(currentUser.requireUserId(auth));}

    @PostMapping("/api/orders/{orderId}/reviews")
    MarketplaceInteractionService.ReviewView review(Authentication auth,@PathVariable UUID orderId,@Valid @RequestBody ReviewRequest request){
        return interactions.createReview(currentUser.requireUserId(auth),orderId,request.rating(),request.body());
    }

    @GetMapping("/api/orders/{orderId}/reviews/mine")
    MarketplaceInteractionService.ReviewView myReview(Authentication auth,@PathVariable UUID orderId){
        return interactions.reviewForOrder(currentUser.requireUserId(auth),orderId);
    }

    @PutMapping("/api/reviews/{id}")
    MarketplaceInteractionService.ReviewView updateReview(Authentication auth,@PathVariable UUID id,@Valid @RequestBody ReviewRequest request){
        return interactions.editReview(currentUser.requireUserId(auth),id,request.rating(),request.body());
    }

    @GetMapping("/api/listings/{listingId}/reviews")
    MarketplaceInteractionService.PageResult<MarketplaceInteractionService.ReviewView> reviews(Authentication auth,
            @PathVariable UUID listingId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return interactions.reviewsForListing(currentUser.requireUserId(auth),listingId,page,size);
    }

    @GetMapping("/api/chefs/{chefId}/rating")
    MarketplaceInteractionService.RatingSummary rating(Authentication auth,@PathVariable UUID chefId){return interactions.ratingForChef(currentUser.requireUserId(auth),chefId);}

    @PutMapping("/api/favourites/listings/{id}")
    void favouriteListing(Authentication auth,@PathVariable UUID id){interactions.favouriteListing(currentUser.requireUserId(auth),id,true);}

    @DeleteMapping("/api/favourites/listings/{id}")
    void unfavouriteListing(Authentication auth,@PathVariable UUID id){interactions.favouriteListing(currentUser.requireUserId(auth),id,false);}

    @PutMapping("/api/favourites/chefs/{id}")
    void favouriteChef(Authentication auth,@PathVariable UUID id){interactions.favouriteChef(currentUser.requireUserId(auth),id,true);}

    @DeleteMapping("/api/favourites/chefs/{id}")
    void unfavouriteChef(Authentication auth,@PathVariable UUID id){interactions.favouriteChef(currentUser.requireUserId(auth),id,false);}

    @GetMapping("/api/favourites")
    List<MarketplaceInteractionService.FavouriteView> favourites(Authentication auth){return interactions.favourites(currentUser.requireUserId(auth));}

    @PostMapping("/api/orders/{orderId}/pickup-code")
    MarketplaceInteractionService.PickupCode pickupCode(Authentication auth,@PathVariable UUID orderId){
        return interactions.issuePickupCode(currentUser.requireUserId(auth),orderId);
    }

    @PostMapping("/api/orders/{orderId}/verify-pickup")
    FoodOrderController.OrderResponse verifyPickup(Authentication auth,@PathVariable UUID orderId,@Valid @RequestBody PickupRequest request){
        return FoodOrderController.OrderResponse.from(interactions.verifyPickupCode(currentUser.requireUserId(auth),orderId,request.code()));
    }

    public record MessageRequest(@NotBlank @Size(max=2000) String body){}
    public record ReviewRequest(@Min(1) @Max(5) int rating,@Size(max=2000) String body){}
    public record PickupRequest(@NotBlank @Size(min=6,max=6) String code){}
    public record UnreadCount(int count){}
}
