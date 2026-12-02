package com.oursociety.internal;

import com.oursociety.adminaccount.AdminAccountService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/** Lets Marketplace fail closed against current Identity account status and credential version. */
@RestController
@RequestMapping("/api/internal/v1/admin-sessions")
public class InternalAdminSessionController {
    private final AdminAccountService accounts;

    public InternalAdminSessionController(AdminAccountService accounts) { this.accounts = accounts; }

    @GetMapping("/{id}")
    SessionStatus validate(Authentication authentication, @PathVariable UUID id,
                           @RequestParam int credentialVersion, @RequestParam String role,
                           @RequestParam UUID sessionId) {
        boolean serviceCall = authentication != null && authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority).anyMatch("ROLE_SERVICE"::equals);
        if (!serviceCall) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Service authentication required");
        return new SessionStatus(accounts.isMarketplaceSessionActive(id, credentialVersion, role, sessionId));
    }

    public record SessionStatus(boolean active) {}
}
