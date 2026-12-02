package com.oursociety.devtest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.net.InetAddress;

/** Test identities are available only in the explicitly opted-in local profile and only from loopback peers. */
@RestController
@RequestMapping("/api/dev/test-auth")
@Profile("local-test")
@ConditionalOnProperty(name = "app.dev-test-auth.enabled", havingValue = "true")
public class LocalTestAuthController {
    private final LocalTestAuthService authentication;

    public LocalTestAuthController(LocalTestAuthService authentication) {
        this.authentication = authentication;
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest,
                      HttpServletResponse servletResponse) {
        if (!isLoopback(servletRequest.getRemoteAddr())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Local test authentication is loopback-only");
        }
        LocalTestFixtureService.TestIdentity identity;
        try {
            identity = LocalTestFixtureService.TestIdentity.fromRequest(request.identity());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose RESIDENT or CHEF");
        }
        authentication.login(identity, servletRequest, servletResponse);
    }

    private static boolean isLoopback(String remoteAddress) {
        if (remoteAddress == null || !remoteAddress.matches("[0-9a-fA-F:.]+")) return false;
        try {
            return InetAddress.getByName(remoteAddress).isLoopbackAddress();
        } catch (Exception ignored) {
            return false;
        }
    }

    public record LoginRequest(@NotBlank @Size(max = 16) @Pattern(regexp = "RESIDENT|CHEF") String identity) {}
}
