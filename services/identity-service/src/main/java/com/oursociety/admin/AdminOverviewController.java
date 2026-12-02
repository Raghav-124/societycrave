package com.oursociety.admin;

import com.oursociety.adminaccount.AdminAccountService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Super Admin-only platform metrics; Marketplace metrics remain owned by the Marketplace service. */
@RestController
@RequestMapping("/api/admin/identity/overview")
public class AdminOverviewController {
    private final AdminOverviewService overview;
    private final AdminAccountService admins;

    public AdminOverviewController(AdminOverviewService overview, AdminAccountService admins) {
        this.overview = overview;
        this.admins = admins;
    }

    @GetMapping
    public AdminOverviewService.Overview get(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean allTime) {
        admins.requireSuperAdmin(jwt);
        return overview.load(AdminDateWindow.of(from, to, allTime));
    }
}
