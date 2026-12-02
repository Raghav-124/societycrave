package com.oursociety.admin;

import com.oursociety.chef.Chef;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import com.oursociety.listing.ListingService;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.security.CookieBearerTokenResolver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockCookie;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@WebMvcTest(controllers = { MarketplaceAdminController.class, com.oursociety.ai.AiAdminController.class,
    OrderCancellationAdminController.class, AdminOverviewController.class, AdminGlobalSearchController.class })
@Import(com.oursociety.config.SecurityConfig.class)
@EnableWebSecurity
@TestPropertySource(properties = {
    "app.frontend-origin=http://localhost:4200",
    "server.servlet.session.cookie.secure=true",
    "spring.security.oauth2.resourceserver.jwt.secret-key-value=test-only-societycrave-jwt-secret-32-bytes"
})
class MarketplaceAdminControllerSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ListingRepository listings;

    @MockitoBean
    private ListingService listingService;

    @MockitoBean
    private FoodOrderRepository orders;

    @MockitoBean
    private com.oursociety.complaint.ComplaintService complaints;

    @MockitoBean
    private com.oursociety.settlement.ChefSettlementService settlements;

    @MockitoBean
    private com.oursociety.security.CurrentUserService currentUser;

    @MockitoBean
    private com.oursociety.payment.RefundService refunds;

    @MockitoBean
    private com.oursociety.chef.ChefRepository chefs;

    @MockitoBean
    private com.oursociety.payment.PaymentRepository payments;

    @MockitoBean
    private AdminActionAuditRepository audit;

    @MockitoBean
    private com.oursociety.order.CashCancellationAssessmentRepository cashAssessments;

    @MockitoBean
    private com.oursociety.ai.AiService aiService;

    @MockitoBean
    private AdminOverviewService overview;

    @MockitoBean
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @MockitoBean
    private CookieBearerTokenResolver bearerTokenResolver;

    @MockitoBean
    private com.oursociety.identity.IdentityClient identityClient;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReadMarketplaceAdministration() throws Exception {
        when(listings.searchForAdmin(isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of()));
        when(orders.findAllForAdmin(isNull(), isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of()));

        var response = mvc.perform(get("/api/admin/marketplace/listings"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(header().string("X-Page", "0"))
            .andExpect(header().string("X-Total-Elements", "0"))
            .andReturn().getResponse();
        var csrfCookie = response.getCookie("SC-XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();
        assertThat(csrfCookie.getPath()).isEqualTo("/");
        assertThat(csrfCookie.getSecure()).isTrue();
        assertThat(csrfCookie.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(csrfCookie.isHttpOnly()).isFalse();

        mvc.perform(get("/api/admin/marketplace/orders"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray());

        when(payments.findAllWithOrder(isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of()));
        when(audit.findTop100ByOrderByCreatedAtDesc()).thenReturn(List.of());
        mvc.perform(get("/api/admin/marketplace/payments")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/marketplace/audit")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MARKETPLACE_ADMIN")
    void marketplaceAdminCanReadMarketplaceAdministration() throws Exception {
        when(listings.searchForAdmin(isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/api/admin/marketplace/listings"))
            .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MARKETPLACE_ADMIN")
    void marketplaceAdminCanReadOnlyMarketplaceAggregatesAndSearch() throws Exception {
        when(overview.load(any())).thenReturn(new AdminOverviewService.Overview(0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,
            List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),"UTC"));
        mvc.perform(get("/api/admin/marketplace/overview")).andExpect(status().isOk())
            .andExpect(jsonPath("$.orders").value(0));
        mvc.perform(get("/api/admin/marketplace/search").param("q", "order-123"))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test
    @WithMockUser(roles = "RESIDENT")
    void residentCannotCallNewMarketplaceAnalyticsOrSearch() throws Exception {
        mvc.perform(get("/api/admin/marketplace/overview")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/marketplace/search").param("q", "order-123"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(overview, jdbc);
    }

    @Test
    @WithMockUser(roles = "RESIDENT")
    void residentCannotReadMarketplaceAdministration() throws Exception {
        mvc.perform(get("/api/admin/marketplace/listings"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/marketplace/payments"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/marketplace/orders/{id}/waive-cancellation-charge", UUID.randomUUID())
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"approved review\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/marketplace/complaints/{id}/ai-summary", UUID.randomUUID())
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles="MARKETPLACE_ADMIN")
    void adminWaiverIsAuthorizedAndRecordsReasonAndRequestedRefund() throws Exception {
        UUID orderId=UUID.randomUUID(),adminId=UUID.randomUUID(),residentId=UUID.randomUUID();
        var chef=new com.oursociety.chef.Chef(UUID.randomUUID(),UUID.randomUUID(),"Chef",null,"Bio","Indian","Meals","Lobby");
        var listing=new Listing(chef,"Meal","Fresh",12_000,3,"Lobby");
        var order=new com.oursociety.order.FoodOrder(residentId,listing,2,"A-1",com.oursociety.order.FoodOrder.PaymentMethod.RAZORPAY);
        org.springframework.test.util.ReflectionTestUtils.setField(order,"id",orderId);
        order.applyCancellationPolicy(new com.oursociety.order.CancellationPolicy.Snapshot("v1",5,25,80));
        order.markPaid();order.cancel(residentId,"resident cancellation",19_200,4_800);
        when(orders.findByIdForUpdate(orderId)).thenReturn(java.util.Optional.of(order));
        when(currentUser.requireUserId(any())).thenReturn(adminId);
        when(refunds.remainingCapturedPaise(orderId)).thenReturn(19_200L);
        MockCookie csrfCookie=issueBrowserCsrfCookie();

        mvc.perform(post("/api/admin/marketplace/orders/{id}/waive-cancellation-charge",orderId)
                .cookie(csrfCookie).header("X-XSRF-TOKEN",csrfCookie.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"customer service review\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.waivedAmountPaise").value(19_200))
            .andExpect(jsonPath("$.revisedRefundPaise").value(24_000));
        verify(refunds).requestAdminRefundAfterCommit(adminId,orderId,19_200L,
            "Admin cancellation-charge waiver: customer service review","sc-waive-"+orderId);
        verify(audit).save(any(AdminActionAudit.class));
    }

    @Test
    void unauthenticatedUserCannotReadMarketplaceAdministration() throws Exception {
        mvc.perform(get("/api/admin/marketplace/listings"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/marketplace/complaints/{id}/ai-summary", UUID.randomUUID())
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanRequestHumanReviewedAiComplaintSummary() throws Exception {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        when(currentUser.requireUserId(org.mockito.ArgumentMatchers.any())).thenReturn(actor);
        when(aiService.summarizeComplaint(actor, id)).thenReturn(new com.oursociety.ai.AiContracts.ComplaintSummary(
            "Sanitized summary", "ORDER", "MEDIUM", "Review the history", "DETERMINISTIC", "Human review required."));
        mvc.perform(post("/api/admin/marketplace/complaints/{id}/ai-summary", id)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.summary").value("Sanitized summary"))
            .andExpect(jsonPath("$.source").value("DETERMINISTIC"));

        verify(aiService).summarizeComplaint(actor, id);
        verify(audit).save(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminPageSizeIsBounded() throws Exception {
        mvc.perform(get("/api/admin/marketplace/listings").param("size", "101"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/marketplace/listings").param("size", "0"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/marketplace/listings").param("page", "-1"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/marketplace/listings").param("q", "x".repeat(129)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void appliesSearchAndStatusBeforeReturningAStablePage() throws Exception {
        when(listings.searchForAdmin(org.mockito.ArgumentMatchers.eq("%rose%"),
            org.mockito.ArgumentMatchers.eq(Listing.Status.ACTIVE), any()))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 25), 50));

        mvc.perform(get("/api/admin/marketplace/listings")
                .param("page", "1").param("size", "25").param("q", " Rose ").param("status", "ACTIVE"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Page", "1"))
            .andExpect(header().string("X-Page-Size", "25"))
            .andExpect(header().string("X-Total-Elements", "50"))
            .andExpect(header().string("X-Has-Previous", "true"));
        verify(listings).searchForAdmin(org.mockito.ArgumentMatchers.eq("%rose%"),
            org.mockito.ArgumentMatchers.eq(Listing.Status.ACTIVE), any());
    }

    @Test
    @WithMockUser(roles = "MARKETPLACE_ADMIN")
    void marketplaceAdminDeactivationUsesListingService() throws Exception {
        UUID listingId = UUID.randomUUID();
        Chef chef = new Chef(UUID.randomUUID(), UUID.randomUUID(), "Chef", null,
            "Home cooking", "Indian", "Lunch", "Lobby");
        Listing listing = new Listing(chef, "Thali", "Fresh", 1200, 4, "Lobby");
        listing.setStatus(Listing.Status.INACTIVE);
        when(listingService.deactivateByAdmin(listingId)).thenReturn(listing);
        when(currentUser.requireUserId(org.mockito.ArgumentMatchers.any())).thenReturn(UUID.randomUUID());
        MockCookie csrfCookie = issueBrowserCsrfCookie();

        mvc.perform(post("/api/admin/marketplace/listings/{listingId}/deactivate", listingId)
                .cookie(csrfCookie)
                .header("X-XSRF-TOKEN", csrfCookie.getValue())
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("INACTIVE"));

        verify(listingService).deactivateByAdmin(listingId);
    }

    @Test
    @WithMockUser(roles = "MARKETPLACE_ADMIN")
    void marketplaceMutationRejectsMissingOrMismatchedBrowserCsrfToken() throws Exception {
        UUID listingId = UUID.randomUUID();
        MockCookie csrfCookie = issueBrowserCsrfCookie();

        mvc.perform(post("/api/admin/marketplace/listings/{listingId}/deactivate", listingId)
                .cookie(csrfCookie)
                .header("X-XSRF-TOKEN", "wrong-token"))
            .andExpect(status().isForbidden());

        verifyNoInteractions(listingService);
    }

    private MockCookie issueBrowserCsrfCookie() throws Exception {
        when(listings.searchForAdmin(isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of()));
        var response = mvc.perform(get("/api/admin/marketplace/listings"))
            .andExpect(status().isOk()).andReturn().getResponse();
        var generated = response.getCookie("SC-XSRF-TOKEN");
        assertThat(generated).isNotNull();
        return new MockCookie("SC-XSRF-TOKEN", generated.getValue());
    }
}
