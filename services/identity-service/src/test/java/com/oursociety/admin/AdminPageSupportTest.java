package com.oursociety.admin;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdminPageSupportTest {
    @Test
    void restrictsPageAndSizeToSafeBounds() {
        assertThrows(ResponseStatusException.class, () -> AdminPageSupport.pageable(-1, 50));
        assertThrows(ResponseStatusException.class, () -> AdminPageSupport.pageable(100_001, 50));
        assertThrows(ResponseStatusException.class, () -> AdminPageSupport.pageable(0, 0));
        assertThrows(ResponseStatusException.class, () -> AdminPageSupport.pageable(0, 101));
        assertEquals(100, AdminPageSupport.pageable(0, 100).getPageSize());
    }

    @Test
    void includesPaginationMetadataWithoutChangingTheArrayBody() {
        var response = AdminPageSupport.response(new PageImpl<>(List.of("row"), PageRequest.of(1, 1), 3));

        assertEquals(List.of("row"), response.getBody());
        assertEquals("1", response.getHeaders().getFirst("X-Page"));
        assertEquals("3", response.getHeaders().getFirst("X-Total-Elements"));
        assertEquals("3", response.getHeaders().getFirst("X-Total-Pages"));
        assertEquals("true", response.getHeaders().getFirst("X-Has-Next"));
        assertEquals("true", response.getHeaders().getFirst("X-Has-Previous"));
    }
}
