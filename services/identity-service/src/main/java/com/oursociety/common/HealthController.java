package com.oursociety.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Lightweight liveness response with no dependency or configuration details. */
@RestController
public class HealthController {
    @GetMapping("/api/health")
    Map<String, String> health() {
        return Map.of("service", "identity-service", "status", "UP");
    }
}
