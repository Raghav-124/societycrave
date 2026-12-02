package com.oursociety.config;

import com.oursociety.auth.AccessTokenService;
import com.oursociety.auth.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Configuration
public class OAuthRedirectHandlers {
    @Bean
    AuthenticationSuccessHandler oauthSuccessHandler(
        @Value("${app.oauth.success-redirect}") String redirect,
        AuthService authService,
        AccessTokenService accessTokenService
    ) {
        return (request, response, authentication) -> {
            if (authentication.getPrincipal() instanceof OidcUser principal) {
                accessTokenService.writeCookie(response, authService.findOrCreateGoogleUser(principal));
            }
            response.sendRedirect(redirect);
        };
    }

    @Bean
    AuthenticationFailureHandler oauthFailureHandler(
        @Value("${app.oauth.failure-redirect}") String redirect,
        AccessTokenService accessTokenService
    ) {
        return (request, response, exception) -> {
            accessTokenService.clearCookie(response);
            response.sendRedirect(redirect + "?error=" + URLEncoder.encode(
                safeMessage(exception), StandardCharsets.UTF_8));
        };
    }

    private static String safeMessage(AuthenticationException exception) {
        return exception.getClass().getSimpleName();
    }
}
