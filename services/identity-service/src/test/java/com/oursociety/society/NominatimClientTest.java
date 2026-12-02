package com.oursociety.society;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.URI;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NominatimClientTest {
    @Test
    void keepsTheRealParasEmperorApartmentAsAnAmbiguousResidentialCandidate() throws Exception {
        String fixture;
        try (var stream=getClass().getResourceAsStream("/fixtures/nominatim-paras-emperor.json")) {
            fixture=new String(java.util.Objects.requireNonNull(stream).readAllBytes(),StandardCharsets.UTF_8);
        }
        RestClient.Builder builder=RestClient.builder().baseUrl("https://nominatim.test");
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(request->assertThat(request.getURI().getRawQuery()).contains("extratags=1"))
            .andRespond(withSuccess(fixture,MediaType.APPLICATION_JSON));
        NominatimClient client=new NominatimClient(builder,"https://nominatim.test","SocietyCrave-test/1.0",true,
            new OpenStreetMapRequestGate(),new SocietyDiscoveryCache());

        ExternalDiscoveryResult result=client.search("Paras Emperor");

        assertThat(result.societies()).hasSize(1);
        assertThat(result.societies().get(0).name()).isEqualTo("Paras Emperor");
        assertThat(result.societies().get(0).classification()).isEqualTo(ResidentialClassification.AMBIGUOUS_APARTMENT);
        assertThat(result.societies().get(0).city()).isEqualTo("Bhopal");
        server.verify();
    }

    @Test
    void nearbySearchSendsOneLocaleIndependentViewboxParameter() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            RestClient.Builder builder = RestClient.builder().baseUrl("https://nominatim.test");
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            server.expect(request -> {
                assertThat(request.getMethod()).isEqualTo(HttpMethod.GET);
                URI uri = request.getURI();
                var parameters = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
                assertThat(parameters.get("viewbox")).hasSize(1);
                assertThat(parameters.getFirst("viewbox")).matches("-?[0-9]+\\.[0-9]{6},-?[0-9]+\\.[0-9]{6},-?[0-9]+\\.[0-9]{6},-?[0-9]+\\.[0-9]{6}");
                assertThat(parameters.getFirst("bounded")).isEqualTo("1");
            }).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

            NominatimClient client = new NominatimClient(builder, "https://nominatim.test", "SocietyCrave-test/1.0", true,
                new OpenStreetMapRequestGate(), new SocietyDiscoveryCache());
            assertThat(client.searchNearby(23.2, 77.4, 10).status()).isEqualTo(DiscoveryProviderStatus.EMPTY);
            server.verify();
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void textSearchKeepsNamedResidentialPlacesAndDropsUnrelatedOrganizations() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://nominatim.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(request -> assertThat(request.getURI().getRawQuery()).contains("namedetails=1"))
            .andRespond(withSuccess("""
                [
                  {"osm_type":"way","osm_id":21,"display_name":"Dwarkadham Society, Bhopal","lat":"23.2","lon":"77.4","category":"place","type":"neighbourhood","name":"Dwarkadham Society","address":{"city":"Bhopal","postcode":"462001"}},
                  {"osm_type":"way","osm_id":22,"display_name":"Central Park, Bhopal","lat":"23.2","lon":"77.4","category":"leisure","type":"park","name":"Central Park","address":{"city":"Bhopal"}},
                  {"osm_type":"node","osm_id":23,"display_name":"Blood Bank, Bhopal","lat":"23.2","lon":"77.4","category":"healthcare","type":"blood_bank","name":"Blood Bank","address":{"city":"Bhopal"}},
                  {"osm_type":"way","osm_id":24,"display_name":"Unnamed residential road, Bhopal","lat":"23.2","lon":"77.4","category":"landuse","type":"residential","address":{"road":"Unnamed residential road","city":"Bhopal"}}
                ]
                """, MediaType.APPLICATION_JSON));

        NominatimClient client = new NominatimClient(builder, "https://nominatim.test", "SocietyCrave-test/1.0", true,
            new OpenStreetMapRequestGate(), new SocietyDiscoveryCache());
        ExternalDiscoveryResult result = client.search("Dwarkadham");

        assertThat(result.status()).isEqualTo(DiscoveryProviderStatus.SUCCESS);
        assertThat(result.societies()).extracting(ExternalSociety::name).containsExactly("Dwarkadham Society");
        assertThat(result.societies().get(0).externalPlaceId()).isEqualTo("WAY:21");
        assertThat(result.societies().get(0).city()).isEqualTo("Bhopal");
        server.verify();
    }

    @Test
    void classifiesTimeoutWithoutLoggingRequestDetails() {
        DiscoveryProviderStatus status = NominatimClient.classifyFailure(
            new ResourceAccessException("request failed", new SocketTimeoutException("timed out")));
        assertThat(status).isEqualTo(DiscoveryProviderStatus.TIMEOUT);
    }

    @Test
    void distinguishesProviderHttpRejectionConnectivityAndMalformedResponse() {
        assertThat(NominatimClient.classifyFailure(new RestClientResponseException(
            "rejected", 503, "Service Unavailable", HttpHeaders.EMPTY, new byte[0], null)))
            .isEqualTo(DiscoveryProviderStatus.HTTP_REJECTED);
        assertThat(NominatimClient.classifyFailure(new ResourceAccessException(
            "connection failed", new UnknownHostException("provider unavailable"))))
            .isEqualTo(DiscoveryProviderStatus.CONNECTIVITY_FAILURE);
        assertThat(NominatimClient.classifyFailure(new RestClientException("invalid response",
            new com.fasterxml.jackson.core.JsonParseException((com.fasterxml.jackson.core.JsonParser) null, "invalid"))))
            .isEqualTo(DiscoveryProviderStatus.INVALID_RESPONSE);
    }

    @Test
    void rejectsMalformedExternalIdentityBeforeProviderLookup() {
        assertThat(NominatimClient.lookupIdentifier("NODE:abc")).isNull();
        assertThat(NominatimClient.lookupIdentifier("NODE:123")).isEqualTo("N123");
    }

    @Test
    void reverseGeocodesContextOnceAndCachesTheRoundedMapCenter() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://nominatim.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(request -> {
            var parameters = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
            assertThat(request.getURI().getPath()).isEqualTo("/reverse");
            assertThat(parameters.getFirst("lat")).isEqualTo("19.076000");
            assertThat(parameters.getFirst("lon")).isEqualTo("72.877000");
            assertThat(parameters.getFirst("zoom")).isEqualTo("10");
        }).andRespond(withSuccess("""
            {"address":{"neighbourhood":"Bandra West","city":"Mumbai"}}
            """, MediaType.APPLICATION_JSON));

        NominatimClient client = new NominatimClient(builder, "https://nominatim.test", "SocietyCrave-test/1.0", true,
            new OpenStreetMapRequestGate(), new SocietyDiscoveryCache());

        assertThat(client.reverseGeocode(19.0760001, 72.8770001))
            .isEqualTo(new LocationContext("Bandra West", "Mumbai"));
        assertThat(client.reverseGeocode(19.0760002, 72.8770002))
            .isEqualTo(new LocationContext("Bandra West", "Mumbai"));
        server.verify();
    }
}
