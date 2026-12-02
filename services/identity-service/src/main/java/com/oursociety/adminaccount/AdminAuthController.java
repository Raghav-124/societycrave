package com.oursociety.adminaccount;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Password-based endpoints for administrators; no Google OAuth identity is accepted here. */
@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {
    private final AdminAccountService accounts;
    private final AdminTokenService tokens;
    private final AdminLoginRateLimiter limiter;

    public AdminAuthController(AdminAccountService accounts, AdminTokenService tokens, AdminLoginRateLimiter limiter) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.limiter = limiter;
    }

    @PostMapping("/auth/login")
    AdminResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest,
                        HttpServletResponse response) {
        String remoteAddress = servletRequest.getRemoteAddr();
        limiter.check(request.username(), remoteAddress);
        try {
            AdminAccount account = accounts.authenticate(request.username(), request.password());
            limiter.succeeded(request.username(), remoteAddress);
            tokens.writeCookie(response, account);
            return AdminResponse.from(account);
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value()) {
                limiter.failed(request.username(), remoteAddress);
                accounts.recordLoginFailure(request.username());
            }
            throw exception;
        }
    }

    @GetMapping("/auth/me")
    AdminResponse me(@AuthenticationPrincipal Jwt jwt) {
        return AdminResponse.from(accounts.requireSession(jwt, true));
    }

    @PostMapping("/auth/logout")
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        tokens.logout(request, response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/password")
    AdminResponse changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request,
                                 HttpServletResponse response) {
        AdminAccount account = accounts.changeOwnPassword(jwt, request.currentPassword(), request.newPassword());
        tokens.writeCookie(response, account);
        return AdminResponse.from(account);
    }

    @GetMapping("/accounts")
    List<AccountResponse> listAccounts(@AuthenticationPrincipal Jwt jwt) {
        return accounts.listAccounts(jwt).stream().map(AccountResponse::from).toList();
    }

    @GetMapping("/accounts/audit")
    List<AccountAuditResponse> accountAudit(@AuthenticationPrincipal Jwt jwt) {
        accounts.requireSuperAdmin(jwt);
        return accounts.auditHistory().stream().map(AccountAuditResponse::from).toList();
    }

    @PostMapping("/accounts")
    AccountResponse createAccount(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateAccountRequest request) {
        return AccountResponse.from(accounts.createMarketplaceAdmin(jwt, request.username(), request.temporaryPassword()));
    }

    @PostMapping("/accounts/{username}/password-reset")
    AccountResponse resetPassword(@AuthenticationPrincipal Jwt jwt, @PathVariable String username,
                                  @Valid @RequestBody TemporaryPasswordRequest request) {
        return AccountResponse.from(accounts.resetMarketplacePassword(jwt, username, request.temporaryPassword()));
    }

    @PatchMapping("/accounts/{username}/activation")
    AccountResponse setActivation(@AuthenticationPrincipal Jwt jwt, @PathVariable String username,
                                  @Valid @RequestBody ActivationRequest request) {
        return AccountResponse.from(accounts.setMarketplaceAdminActive(jwt, username, request.active()));
    }

    public record LoginRequest(@NotBlank @Size(max = 64) String username, @NotBlank @Size(max = 128) String password) {}
    public record ChangePasswordRequest(@NotBlank @Size(max = 128) String currentPassword,
                                        @NotBlank @Size(min = 14, max = 128) String newPassword) {}
    public record CreateAccountRequest(@NotBlank @Size(min = 3, max = 64) String username,
                                       @NotBlank @Size(min = 14, max = 128) String temporaryPassword) {}
    public record TemporaryPasswordRequest(@NotBlank @Size(min = 14, max = 128) String temporaryPassword) {}
    public record ActivationRequest(boolean active) {}

    public record AdminResponse(UUID id, String username, String role, boolean mustChangePassword,
                               Instant lastSuccessfulLoginAt) {
        static AdminResponse from(AdminAccount account) {
            return new AdminResponse(account.getId(), account.getUsername(), account.getRole().name(),
                account.isMustChangePassword(), account.getLastSuccessfulLoginAt());
        }
    }

    public record AccountResponse(UUID id, String username, String role, boolean active, boolean mustChangePassword,
                                  Instant createdAt, Instant updatedAt, Instant lastSuccessfulLoginAt) {
        static AccountResponse from(AdminAccount account) {
            return new AccountResponse(account.getId(), account.getUsername(), account.getRole().name(),
                account.isActive(), account.isMustChangePassword(), account.getCreatedAt(), account.getUpdatedAt(),
                account.getLastSuccessfulLoginAt());
        }
    }

    public record AccountAuditResponse(UUID id, UUID actorAdminId, String actorUsername, String action,
                                       String targetUsername, String outcome, Instant createdAt) {
        static AccountAuditResponse from(AdminAccountAudit item) {
            return new AccountAuditResponse(item.getId(), item.getActorAdminId(), item.getActorUsername(),
                item.getAction(), item.getTargetUsername(), item.getOutcome(), item.getCreatedAt());
        }
    }
}
