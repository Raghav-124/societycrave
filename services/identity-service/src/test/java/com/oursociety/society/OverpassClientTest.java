package com.oursociety.society;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OverpassClientTest {
    @Test
    void createsOneBoundedResidentialQueryWithAResultLimit() {
        String query = OverpassClient.query(List.of(new OverpassClient.Box(23.0, 77.0, 23.2, 77.2)));

        assertThat(query).contains("[out:json][timeout:8]")
            .contains("landuse\"=\"residential")
            .contains("building\"~\"^(apartments|residential|dormitory)$")
            .contains("23.000000,77.000000,23.200000,77.200000")
            .endsWith("out center tags 100;")
            .contains("tourism\"=\"apartment");
        assertThat(query).doesNotContain("amenity");
    }

    @Test
    void splitsBoxesAtTheAntimeridianAndCoversAllLongitudesAtAPole() {
        assertThat(OverpassClient.boundingBoxes(0, 179.95, 10)).hasSize(2);
        assertThat(OverpassClient.boundingBoxes(89.99, 20, 10))
            .singleElement()
            .satisfies(box -> assertThat(box.west()).isEqualTo(-180));
    }

    @Test
    void acceptsNamedResidentialFeaturesAndRejectsParksAndOrganizations() {
        var apartments = new OverpassClient.Element("way", 1, null, null,
            null, Map.of("building", "apartments", "name", "Garden Apartments"));
        var housingArea = new OverpassClient.Element("relation", 2, null, null,
            null, Map.of("landuse", "residential", "name", "Rose Residency"));
        var park = new OverpassClient.Element("way", 3, null, null,
            null, Map.of("leisure", "park", "name", "Central Park"));
        var hospital = new OverpassClient.Element("node", 4, 23.2, 77.4,
            null, Map.of("amenity", "hospital", "name", "City Hospital"));
        var unnamed = new OverpassClient.Element("way", 5, null, null,
            null, Map.of("landuse", "residential"));
        var ambiguous = new OverpassClient.Element("node", 6, 23.2, 77.4,
            null, Map.of("tourism", "apartment", "name", "Residence candidate"));
        var hotel = new OverpassClient.Element("node", 7, 23.2, 77.4,
            null, Map.of("tourism", "hotel", "name", "Apartment Hotel"));

        assertThat(OverpassClient.isResidential(apartments)).isTrue();
        assertThat(OverpassClient.isResidential(housingArea)).isTrue();
        assertThat(OverpassClient.isResidential(park)).isFalse();
        assertThat(OverpassClient.isResidential(hospital)).isFalse();
        assertThat(OverpassClient.isResidential(unnamed)).isFalse();
        assertThat(OverpassClient.classify(ambiguous)).isEqualTo(ResidentialClassification.AMBIGUOUS_APARTMENT);
        assertThat(OverpassClient.isResidential(hotel)).isFalse();
    }
}
