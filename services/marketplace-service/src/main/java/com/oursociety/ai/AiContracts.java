package com.oursociety.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Bounded request/response shapes shared by authenticated AI endpoints. */
public final class AiContracts {
    private AiContracts() {}

    public record RecommendationRequest(@NotNull UUID societyId,
                                       @Size(max = 8) List<@Size(max = 48) String> dietaryPreferences,
                                       @Min(0) Integer minPricePaise, @Min(0) Integer maxPricePaise) {}
    public record NaturalSearchRequest(@NotNull UUID societyId, @NotBlank @Size(max = 500) String query) {}
    public record DescriptionRequest(@NotBlank @Size(max = 120) String dishName,
                                     @NotBlank @Size(max = 500) String ingredients,
                                     @NotBlank @Size(max = 80) String dietaryCategory,
                                     @NotBlank @Size(max = 120) String portionInformation,
                                     @NotBlank @Size(max = 300) String preparationDetails,
                                     @Size(max = 300) String specialCharacteristics) {}
    public record ChefAdviceRequest(@Size(max = 200) String topic) {}
    public record ChatRequest(@NotBlank @Size(max = 1200) String question) {}

    public record ListingCard(UUID id, String title, String description, String chefName,
                              int pricePaise, int availableQuantity, String foodCategories) {}
    public record RecommendationResponse(List<ListingCard> recommendations, String source,
                                        String note) {}
    public record SearchFilters(List<String> terms, boolean vegetarianOnly, Integer maxPricePaise,
                                boolean favouriteChefsOnly) {}
    public record SearchResponse(List<ListingCard> listings, SearchFilters filters, String source,
                                String note) {}
    public record DescriptionDraft(String description, String source, String reviewNotice) {}
    public record Metric(String label, long value, String unit, String period) {}
    public record ChefAdviceResponse(List<Metric> observedMetrics, List<String> suggestions,
                                     String source, String note) {}
    public record ChatResponse(String answer, String source, List<String> recentOrderFacts) {}
    public record ComplaintSummary(String summary, String category, String suggestedPriority,
                                   String suggestedNextAction, String source,
                                   String reviewNotice) {}

    /** Spring AI maps structured provider responses to this type before deterministic validation. */
    public record SearchIntent(List<String> terms, Boolean vegetarianOnly, Integer maxPricePaise,
                               Boolean favouriteChefsOnly) {}
    public record CandidateRanking(List<String> candidateCodes) {}
    public record GeneratedDescription(String description) {}
    public record ChefSuggestions(List<String> suggestions) {}
    public record ComplaintBrief(String summary, String category, String suggestedPriority,
                                 String suggestedNextAction) {}
}
