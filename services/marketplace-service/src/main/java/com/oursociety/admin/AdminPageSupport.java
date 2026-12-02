package com.oursociety.admin;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** Keeps admin collection endpoints bounded while preserving their existing JSON array response shape. */
final class AdminPageSupport {
    static final int DEFAULT_SIZE = 50;
    static final int MAX_SIZE = 100;
    static final int MAX_PAGE = 100_000;

    private AdminPageSupport() {}

    static Pageable pageable(int page, int size) {
        if (page < 0 || page > MAX_PAGE || size < 1 || size > MAX_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Page must be between 0 and " + MAX_PAGE + " and size must be between 1 and " + MAX_SIZE);
        }
        // UUID order is stable between requests and avoids rows moving as newer records are inserted.
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
    }

    static <T> ResponseEntity<java.util.List<T>> response(Page<T> result) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Page", Integer.toString(result.getNumber()));
        headers.set("X-Page-Size", Integer.toString(result.getSize()));
        headers.set("X-Total-Elements", Long.toString(result.getTotalElements()));
        headers.set("X-Total-Pages", Integer.toString(result.getTotalPages()));
        headers.set("X-Has-Next", Boolean.toString(result.hasNext()));
        headers.set("X-Has-Previous", Boolean.toString(result.hasPrevious()));
        return ResponseEntity.ok().headers(headers).body(result.getContent());
    }
}
