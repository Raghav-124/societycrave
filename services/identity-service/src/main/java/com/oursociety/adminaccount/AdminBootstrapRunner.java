package com.oursociety.adminaccount;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the initial Super Admin only when deployment configuration explicitly opts in. */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {
    private final boolean enabled;
    private final String username;
    private final String password;
    private final AdminAccountService accounts;

    public AdminBootstrapRunner(@Value("${app.admin-auth.bootstrap-enabled:false}") boolean enabled,
                                @Value("${app.admin-auth.bootstrap-username:}") String username,
                                @Value("${app.admin-auth.bootstrap-password:}") String password,
                                AdminAccountService accounts) {
        this.enabled = enabled;
        this.username = username;
        this.password = password;
        this.accounts = accounts;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) return;
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Admin bootstrap requires SUPER_ADMIN_USERNAME and SUPER_ADMIN_PASSWORD");
        }
        accounts.bootstrap(username, password);
    }
}
