package com.oursociety.admin;

import com.oursociety.adminaccount.AdminAccount;
import com.oursociety.adminaccount.AdminAccountRepository;
import com.oursociety.adminaccount.AdminAccountService;
import com.oursociety.membership.MembershipRepository;
import com.oursociety.society.SocietyRepository;
import com.oursociety.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/** Searches only Identity-owned resources and returns minimal details to the Super Admin. */
@RestController
@RequestMapping("/api/admin/identity/search")
public class AdminGlobalSearchController {
    private static final PageRequest TOP = PageRequest.of(0, 5, Sort.by("id").ascending());
    private final AdminAccountService admins;
    private final AdminAccountRepository adminAccounts;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final SocietyRepository societies;

    public AdminGlobalSearchController(AdminAccountService admins, AdminAccountRepository adminAccounts,
            UserRepository users, MembershipRepository memberships, SocietyRepository societies) {
        this.admins = admins;
        this.adminAccounts = adminAccounts;
        this.users = users;
        this.memberships = memberships;
        this.societies = societies;
    }

    @GetMapping
    public List<Result> search(@AuthenticationPrincipal Jwt jwt, @RequestParam String q) {
        admins.requireSuperAdmin(jwt);
        String query = clean(q);
        String pattern = "%" + query.toLowerCase(java.util.Locale.ROOT) + "%";
        List<Result> result = new ArrayList<>();
        users.searchForAdmin(pattern, null, TOP).forEach(user -> result.add(new Result("RESIDENT", user.getId().toString(),
            user.getDisplayName() == null || user.getDisplayName().isBlank() ? "Resident account" : user.getDisplayName(),
            "Account · " + user.getId().toString().substring(0, 8), "/admin/users")));
        societies.searchForAdmin(pattern, TOP).forEach(society -> result.add(new Result("SOCIETY", society.getId().toString(),
            society.getName(), society.getLocality() + ", " + society.getCity(), "/admin/societies")));
        memberships.searchForAdmin(pattern, null, TOP).forEach(membership -> result.add(new Result("MEMBERSHIP",
            membership.getId().toString(), membership.getSociety().getName() + " membership",
            "Status · " + membership.getStatus().name(), "/admin/memberships")));
        adminAccounts.findTop5ByUsernameContainingIgnoreCaseOrderByUsernameAsc(query).stream()
            .filter(account -> account.getRole() == AdminAccount.AdminRole.MARKETPLACE_ADMIN)
            .forEach(account -> result.add(new Result("ADMIN_ACCOUNT", account.getId().toString(), account.getUsername(),
                "Marketplace Admin", "/admin/accounts")));
        return result.stream().limit(20).toList();
    }

    private static String clean(String value) {
        if (value == null || value.trim().length() < 2 || value.trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search must contain 2 to 100 characters");
        }
        return value.trim();
    }

    public record Result(String type, String id, String title, String detail, String route) {}
}
