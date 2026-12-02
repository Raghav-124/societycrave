package com.oursociety.ai;

import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static com.oursociety.ai.AiContracts.*;

/** Authenticated API facade for resident and chef AI assistance; ownership checks remain in the service layer. */
@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiService ai;
    private final CurrentUserService currentUser;

    public AiController(AiService ai, CurrentUserService currentUser) {
        this.ai = ai;
        this.currentUser = currentUser;
    }

    @PostMapping("/recommendations")
    RecommendationResponse recommendations(Authentication authentication,
            @Valid @RequestBody RecommendationRequest request) {
        return ai.recommend(user(authentication), request);
    }

    @PostMapping("/search")
    SearchResponse search(Authentication authentication, @Valid @RequestBody NaturalSearchRequest request) {
        return ai.naturalSearch(user(authentication), request);
    }

    @PostMapping("/listing-description")
    DescriptionDraft listingDescription(Authentication authentication, @Valid @RequestBody DescriptionRequest request) {
        return ai.draftDescription(user(authentication), request);
    }

    @PostMapping("/chef-advice")
    ChefAdviceResponse chefAdvice(Authentication authentication, @Valid @RequestBody ChefAdviceRequest request) {
        return ai.chefAdvice(user(authentication), request.topic());
    }

    @PostMapping("/chat")
    ChatResponse chat(Authentication authentication, @Valid @RequestBody ChatRequest request) {
        return ai.chat(user(authentication), request);
    }

    private UUID user(Authentication authentication) { return currentUser.requireUserId(authentication); }
}
