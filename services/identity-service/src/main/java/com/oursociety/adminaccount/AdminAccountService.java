package com.oursociety.adminaccount;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Owns password authentication, account lifecycle and current-version checks for administrative identities. */
@Service
public class AdminAccountService {
    private final AdminAccountRepository accounts;
    private final BCryptPasswordEncoder passwords;
    private final AdminAccountAuditRepository audit;
    private final AdminSessionService sessions;
    private final String dummyPasswordHash;

    public AdminAccountService(AdminAccountRepository accounts, BCryptPasswordEncoder passwords,
                               AdminAccountAuditRepository audit, AdminSessionService sessions) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.audit = audit;
        this.sessions = sessions;
        this.dummyPasswordHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AdminAccount bootstrap(String username, String password) {
        String normalized = normalizeUsername(username);
        AdminPasswordPolicy.validate(password);
        List<AdminAccount> superAdmins = accounts.lockActiveByRole(AdminAccount.AdminRole.ADMIN);
        if (superAdmins.size() > 1) throw new IllegalStateException("Multiple active Super Admin accounts require review");
        if (!superAdmins.isEmpty()) {
            AdminAccount existing = superAdmins.get(0);
            if (!existing.getUsername().equals(normalized)) {
                throw new IllegalStateException("A Super Admin exists with a different username; bootstrap will not create another");
            }
            return existing;
        }
        if (accounts.findByUsername(normalized).isPresent()) {
            throw new IllegalStateException("Bootstrap username is already assigned to a non-Super Admin account");
        }
        AdminAccount account = accounts.save(new AdminAccount(normalized, passwords.encode(password),
            AdminAccount.AdminRole.ADMIN, false));
        audit(null, null, "BOOTSTRAP_CREATED", normalized, "SUCCESS");
        return account;
    }

    @Transactional
    public AdminAccount authenticate(String username, String rawPassword) {
        String normalized = safeNormalize(username);
        AdminAccount account = normalized == null ? null : accounts.findByUsername(normalized).orElse(null);
        // A fixed BCrypt comparison for unknown accounts avoids exposing username existence by timing.
        boolean matches = passwords.matches(rawPassword == null ? "" : rawPassword,
            account == null ? dummyPasswordHash : account.getPasswordHash());
        if (!matches || account == null || !account.isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        account.recordSuccessfulLogin();
        audit(account.getId(), account.getUsername(), "LOGIN", account.getUsername(), "SUCCESS");
        return account;
    }

    @Transactional(readOnly = true)
    public AdminAccount requireSession(Jwt jwt, boolean allowPasswordChange) {
        if (jwt == null || !"admin".equals(jwt.getClaimAsString("token_use"))) throw unauthorized();
        UUID id;
        try { id = UUID.fromString(jwt.getSubject()); }
        catch (RuntimeException exception) { throw unauthorized(); }
        AdminAccount account = accounts.findById(id).orElseThrow(AdminAccountService::unauthorized);
        Integer version = jwt.getClaim("credential_version");
        String role = jwt.getClaimAsStringList("roles") == null || jwt.getClaimAsStringList("roles").size() != 1
            ? null : jwt.getClaimAsStringList("roles").get(0);
        UUID sessionId;
        try { sessionId = UUID.fromString(jwt.getId()); }
        catch (RuntimeException exception) { throw unauthorized(); }
        if (!account.isActive() || version == null || version != account.getCredentialVersion()
            || role == null || !account.getRole().name().equals(role)
            || !sessions.active(sessionId, account.getId(), account.getCredentialVersion())
            || (!allowPasswordChange && account.isMustChangePassword())) throw unauthorized();
        return account;
    }

    @Transactional(readOnly = true)
    public List<AdminAccount> listAccounts(Jwt actor) {
        requireSuperAdmin(actor);
        return accounts.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<AdminAccountAudit> auditHistory() { return audit.findTop200ByOrderByCreatedAtDesc(); }

    @Transactional
    public AdminAccount createMarketplaceAdmin(Jwt actor, String username, String temporaryPassword) {
        AdminAccount administrator = requireSuperAdmin(actor);
        String normalized = normalizeUsername(username);
        AdminPasswordPolicy.validate(temporaryPassword);
        if (accounts.findByUsername(normalized).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already assigned");
        }
        AdminAccount created = accounts.save(new AdminAccount(normalized, passwords.encode(temporaryPassword),
            AdminAccount.AdminRole.MARKETPLACE_ADMIN, true));
        audit(administrator.getId(), administrator.getUsername(), "ACCOUNT_CREATED", normalized, "SUCCESS");
        return created;
    }

    @Transactional
    public AdminAccount resetMarketplacePassword(Jwt actor, String username, String temporaryPassword) {
        AdminAccount administrator = requireSuperAdmin(actor);
        AdminPasswordPolicy.validate(temporaryPassword);
        AdminAccount target = marketplaceAccountForUpdate(username);
        target.changePassword(passwords.encode(temporaryPassword), true);
        audit(administrator.getId(), administrator.getUsername(), "PASSWORD_RESET", target.getUsername(), "SUCCESS");
        return target;
    }

    @Transactional
    public AdminAccount setMarketplaceAdminActive(Jwt actor, String username, boolean active) {
        AdminAccount administrator = requireSuperAdmin(actor);
        AdminAccount target = marketplaceAccountForUpdate(username);
        if (target.isActive() != active) target.setActive(active);
        audit(administrator.getId(), administrator.getUsername(), active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
            target.getUsername(), "SUCCESS");
        return target;
    }

    @Transactional
    public AdminAccount changeOwnPassword(Jwt jwt, String currentPassword, String newPassword) {
        AdminAccount target = requireSession(jwt, true);
        AdminPasswordPolicy.validate(newPassword);
        if (!passwords.matches(currentPassword == null ? "" : currentPassword, target.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (passwords.matches(newPassword, target.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password different from the current password");
        }
        target.changePassword(passwords.encode(newPassword), false);
        audit(target.getId(), target.getUsername(), "PASSWORD_CHANGED", target.getUsername(), "SUCCESS");
        return target;
    }

    @Transactional(readOnly = true)
    public boolean isMarketplaceSessionActive(UUID id, int credentialVersion, String role, UUID sessionId) {
        return accounts.findById(id).filter(account -> account.isActive()
            && !account.isMustChangePassword()
            && account.getCredentialVersion() == credentialVersion
            && account.getRole().name().equals(role)
            && sessions.active(sessionId, id, credentialVersion)).isPresent();
    }

    @Transactional
    public void recordLoginFailure(String username) {
        audit(null, safeNormalize(username), "LOGIN", safeNormalize(username), "FAILURE");
    }

    @Transactional(readOnly = true)
    public AdminAccount requireSuperAdmin(Jwt jwt) {
        AdminAccount account = requireSession(jwt, false);
        if (account.getRole() != AdminAccount.AdminRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Super Admin role required");
        }
        return account;
    }

    private AdminAccount marketplaceAccountForUpdate(String username) {
        String normalized = normalizeUsername(username);
        AdminAccount target = accounts.findByUsernameForUpdate(normalized).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Marketplace Admin not found"));
        if (target.getRole() != AdminAccount.AdminRole.MARKETPLACE_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only Marketplace Admin accounts can be managed here");
        }
        return target;
    }

    public static String normalizeUsername(String username) {
        String normalized = safeNormalize(username);
        if (normalized == null || !normalized.matches("[a-z0-9][a-z0-9._-]{2,63}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username must be 3–64 letters, digits, dots, dashes or underscores");
        }
        return normalized;
    }

    private static String safeNormalize(String username) {
        return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }

    private void audit(UUID actorId, String actorName, String action, String targetName, String outcome) {
        audit.save(new AdminAccountAudit(actorId, actorName, action, targetName, outcome));
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Administrative session is invalid or has been revoked");
    }
}
