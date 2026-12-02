package com.oursociety.adminaccount;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AdminBootstrapRunnerTest {
    @Test void disabledBootstrapDoesNothing() {
        AdminAccountService accounts = mock(AdminAccountService.class);
        new AdminBootstrapRunner(false, "", "", accounts).run(new DefaultApplicationArguments());
        verifyNoInteractions(accounts);
    }

    @Test void enabledBootstrapFailsSafelyWhenCredentialsAreMissing() {
        AdminAccountService accounts = mock(AdminAccountService.class);
        assertThrows(IllegalStateException.class,
            () -> new AdminBootstrapRunner(true, "", "", accounts).run(new DefaultApplicationArguments()));
        verifyNoInteractions(accounts);
    }
}
