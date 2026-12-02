package com.oursociety.society;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SocietyServiceTest {
    private SocietyRepository societies;
    private NominatimClient nominatim;
    private OverpassClient overpass;
    private SocietyDiscoveryCache cache;
    private SocietyRegistrationService registration;
    private SocietyService service;

    @BeforeEach
    void setUp() {
        societies = mock(SocietyRepository.class);
        nominatim = mock(NominatimClient.class);
        overpass = mock(OverpassClient.class);
        cache = mock(SocietyDiscoveryCache.class);
        registration = mock(SocietyRegistrationService.class);
        service = new SocietyService(societies, nominatim, overpass, cache, registration);
        when(nominatim.reverseGeocode(anyDouble(), anyDouble())).thenReturn(LocationContext.empty());
    }

    @Test
    void keepsLocalResultsWhenTheExternalProviderFails() {
        Society stored = society("NODE:31", 23.2, 77.4);
        when(societies.search(anyString(), anyString(), anyString(), anyString(), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(stored)));
        when(nominatim.search("Bhopal")).thenReturn(ExternalDiscoveryResult.of(
            List.of(), DiscoveryProviderStatus.TIMEOUT));

        SocietyService.DiscoveryResponse response = service.searchDetailed("", "", "Bhopal", "");

        assertThat(response.societies()).extracting(SocietyService.SocietyDiscovery::id).containsExactly(stored.getId());
        assertThat(response.providerStatus()).isEqualTo(DiscoveryProviderStatus.TIMEOUT);
        verify(societies).search(eq(""), eq(""), eq("Bhopal"), eq(""), any(Pageable.class));
    }

    @Test
    void rejectsUntrustedExternalIdsBeforeCheckingTheDatabase() {
        assertThatThrownBy(() -> service.importExternal(new SocietyService.ImportRequest(
            "OPENSTREETMAP", "NODE:../../users", "Fake society", "Fake address", "Locality", "City", "1", 0.0, 0.0)))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(societies, cache, nominatim, registration);
    }

    @Test
    void persistsProviderCanonicalFieldsInsteadOfClientSubmittedFields() {
        String id = "WAY:31415";
        ExternalSociety canonical = new ExternalSociety(id, "Verified Apartments", "Verified address",
            "Verified locality", "Verified city", "462001", 23.2, 77.4);
        Society saved = society(id, 23.2, 77.4);
        when(societies.findBySourceAndExternalPlaceId(SocietyService.OPENSTREETMAP, id)).thenReturn(Optional.empty());
        when(cache.place(id)).thenReturn(Optional.of(canonical));
        when(registration.register(canonical)).thenReturn(saved);

        Society result = service.importExternal(new SocietyService.ImportRequest(
            "OPENSTREETMAP", id, "Forged name", "Forged address", "Forged locality", "Forged city", "000000", 0.0, 0.0));

        assertThat(result).isSameAs(saved);
        verify(registration).register(canonical);
        verify(nominatim, never()).lookup(anyString());
    }

    @Test
    void requiresUserConfirmationBeforePersistingAnAmbiguousCanonicalApartment() {
        String id="NODE:4781175342";
        ExternalSociety canonical=new ExternalSociety(id,"Paras Emperor","Bhopal","Hoshangabad Road","Bhopal","462001",
            23.1786432,77.4421934,ResidentialClassification.AMBIGUOUS_APARTMENT);
        when(societies.findBySourceAndExternalPlaceId(SocietyService.OPENSTREETMAP,id)).thenReturn(Optional.empty());
        when(cache.place(id)).thenReturn(Optional.of(canonical));
        when(registration.register(canonical)).thenReturn(society(id,23.1786432,77.4421934));
        SocietyService.ImportRequest unconfirmed=new SocietyService.ImportRequest("OPENSTREETMAP",id,null,null,null,null,null,null,null,false);
        assertThatThrownBy(()->service.importExternal(unconfirmed)).isInstanceOf(ResponseStatusException.class)
            .extracting(error->((ResponseStatusException)error).getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        verify(registration,never()).register(canonical);
        service.importExternal(new SocietyService.ImportRequest("OPENSTREETMAP",id,null,null,null,null,null,null,null,true));
        verify(registration).register(canonical);
    }

    @Test
    void appliesTheRadiusBoundaryAndSortsStoredSocietiesByDistance() {
        Society farther = society("NODE:41", 0.006, 0.0);
        Society nearer = society("NODE:42", 0.001, 0.0);
        Society outside = society("NODE:43", 0.06, 0.0);
        when(societies.findNearbyCandidates(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble(),
            anyDouble(), anyDouble(), anyBoolean(), anyBoolean(), any(Pageable.class)))
            .thenReturn(List.of(farther, nearer, outside));
        when(overpass.nearby(anyDouble(), anyDouble(), anyDouble()))
            .thenReturn(ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY));

        var results = service.nearby(0, 0, 5);

        assertThat(results).extracting(SocietyService.SocietyDiscovery::id)
            .containsExactly(nearer.getId(), farther.getId());
        assertThat(results).allSatisfy(result -> assertThat(result.distanceKm()).isLessThanOrEqualTo(5));
        verify(societies).findNearbyCandidates(eq(0.0), eq(0.0), eq(5.0), anyDouble(), anyDouble(),
            anyDouble(), anyDouble(), eq(false), eq(false), any(Pageable.class));
    }

    @Test
    void acceptsTheExactFiveKmRadiusEdgeButRejectsInvalidRequestCoordinatesAndRadii() {
        double fiveKmLatitude = Math.toDegrees(5.0 / 6371.0088);
        Society atBoundary = society("NODE:501", fiveKmLatitude, 0.0);
        Society outside = society("NODE:502", fiveKmLatitude + 0.00001, 0.0);
        when(societies.findNearbyCandidates(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble(),
            anyDouble(), anyDouble(), anyBoolean(), anyBoolean(), any(Pageable.class)))
            .thenReturn(List.of(atBoundary, outside));
        when(overpass.nearby(anyDouble(), anyDouble(), anyDouble()))
            .thenReturn(ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY));

        var results = service.nearby(0, 0, 5);

        assertThat(results).extracting(SocietyService.SocietyDiscovery::id).containsExactly(atBoundary.getId());
        assertThatThrownBy(() -> service.nearby(91, 0, 5)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.nearby(0, 0, Double.NaN)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.nearby(0, 0, 1)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.nearby(0, 0, 10.1)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void acceptsOnlyTheFourPublishedRadiusChoices(){
        when(societies.findNearbyCandidates(anyDouble(),anyDouble(),anyDouble(),anyDouble(),anyDouble(),
            anyDouble(),anyDouble(),anyBoolean(),anyBoolean(),any(Pageable.class))).thenReturn(List.of());
        for(double radius:List.of(5.0,10.0,25.0,50.0)){
            when(overpass.nearby(19.0,72.0,radius)).thenReturn(ExternalDiscoveryResult.of(List.of(),DiscoveryProviderStatus.EMPTY));
            assertThat(service.nearby(19.0,72.0,radius)).isEmpty();
        }
        verify(societies,times(4)).findNearbyCandidates(anyDouble(),anyDouble(),anyDouble(),anyDouble(),anyDouble(),
            anyDouble(),anyDouble(),anyBoolean(),anyBoolean(),any(Pageable.class));
        assertThatThrownBy(()->service.nearby(19.0,72.0,49.9)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void keepsTheDistanceWhenAnExternalResultResolvesToAnExistingSociety() {
        Society stored = society("NODE:77", 23.201, 77.4);
        ExternalSociety providerResult = new ExternalSociety("NODE:77", "Provider version", "Provider address",
            "Area", "Bhopal", "462001", 23.201, 77.4);
        when(societies.findNearbyCandidates(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble(),
            anyDouble(), anyDouble(), anyBoolean(), anyBoolean(), any(Pageable.class)))
            .thenReturn(List.of(stored));
        when(overpass.nearby(anyDouble(), anyDouble(), anyDouble())).thenReturn(
            ExternalDiscoveryResult.of(List.of(providerResult), DiscoveryProviderStatus.SUCCESS));
        when(societies.findAllBySourceAndExternalPlaceIdIn(SocietyService.OPENSTREETMAP, List.of("NODE:77")))
            .thenReturn(List.of(stored));

        var results = service.nearby(23.2, 77.4, 10);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).id()).isEqualTo(stored.getId());
        assertThat(results.get(0).distanceKm()).isNotNull().isGreaterThan(0);
        assertThat(results.get(0).name()).isEqualTo(stored.getName());
    }

    @Test
    void usesReverseGeocodedContextWhenNearbyPlaceLabelsAreMissing() {
        when(societies.findNearbyCandidates(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble(),
            anyDouble(), anyDouble(), anyBoolean(), anyBoolean(), any(Pageable.class))).thenReturn(List.of());
        when(overpass.nearby(23.2, 77.4, 10)).thenReturn(
            new ExternalDiscoveryResult(List.of(), DiscoveryProviderStatus.EMPTY, "", ""));
        when(nominatim.reverseGeocode(23.2, 77.4)).thenReturn(new LocationContext("Arera Colony", "Bhopal"));

        SocietyService.DiscoveryResponse response = service.nearbyDetailed(23.2, 77.4, 10);

        assertThat(response.locality()).isEqualTo("Arera Colony");
        assertThat(response.city()).isEqualTo("Bhopal");
    }

    private static Society society(String externalId, double latitude, double longitude) {
        Society society = new Society("Saved society " + externalId, "Address", "Locality", "City", "462001",
            latitude, longitude, SocietyService.OPENSTREETMAP, externalId);
        ReflectionTestUtils.setField(society, "id", UUID.randomUUID());
        return society;
    }
}
