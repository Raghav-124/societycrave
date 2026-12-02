package com.oursociety.admin;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The marketplace resource server protects this aggregate endpoint for both admin roles. */
@RestController
@RequestMapping("/api/admin/marketplace/overview")
public class AdminOverviewController {
    private final AdminOverviewService overview;
    public AdminOverviewController(AdminOverviewService overview) { this.overview = overview; }

    @GetMapping
    public AdminOverviewService.Overview get(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean allTime) {
        return overview.load(AdminDateWindow.of(from, to, allTime));
    }
}
