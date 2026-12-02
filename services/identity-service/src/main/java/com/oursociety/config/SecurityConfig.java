package com.oursociety.config;

import com.oursociety.auth.AccessTokenService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/** Separates browser OAuth sessions from the Basic-authenticated Marketplace membership channel. */
@Configuration
public class SecurityConfig {
    private final org.springframework.security.web.authentication.AuthenticationSuccessHandler oauthSuccessHandler;
    private final org.springframework.security.web.authentication.AuthenticationFailureHandler oauthFailureHandler;
    private final Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter;
    private final AccessTokenService accessTokenService;

    public SecurityConfig(
        org.springframework.security.web.authentication.AuthenticationSuccessHandler oauthSuccessHandler,
        org.springframework.security.web.authentication.AuthenticationFailureHandler oauthFailureHandler,
        Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter,
        AccessTokenService accessTokenService,
        BearerTokenResolver adminCookieTokenResolver
    ) {
        this.oauthSuccessHandler = oauthSuccessHandler;
        this.oauthFailureHandler = oauthFailureHandler;
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
        this.accessTokenService = accessTokenService;
        this.adminCookieTokenResolver = adminCookieTokenResolver;
    }

    private final BearerTokenResolver adminCookieTokenResolver;

    @Bean
    SecurityFilterChain filterChain(
        HttpSecurity http,
        CsrfTokenRepository csrfTokens,
        @Value("${server.servlet.session.cookie.name:SC_SESSION}") String sessionCookieName,
        @Value("${server.servlet.session.cookie.path:/}") String sessionCookiePath,
        @Value("${server.servlet.session.cookie.domain:}") String sessionCookieDomain,
        @Value("${server.servlet.session.cookie.secure:false}") boolean secureSessionCookie,
        @Value("${app.dev-test-auth.enabled:false}") boolean localTestAuthEnabled,
        SecurityContextRepository securityContextRepository
    ) throws Exception {
        http
            .cors(cors -> {})
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokens)
                .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                // These routes are browserless: OAuth uses its protocol redirects, while the
                // internal membership route authenticates with the dedicated service account.
                .ignoringRequestMatchers("/oauth2/**", "/login/**", "/api/internal/**"))
            .securityContext(context -> context.securityContextRepository(securityContextRepository))
            .authorizeHttpRequests(authorize -> {
                authorize.requestMatchers("/", "/error", "/api/health", "/oauth2/**", "/login/**", "/api/auth/csrf",
                    "/api/societies/search", "/api/societies/nearby").permitAll();
                authorize.requestMatchers("/api/admin/auth/login", "/api/admin/auth/logout").permitAll();
                authorize.requestMatchers("/api/admin/accounts/**", "/api/admin/identity/**").hasRole("ADMIN");
                authorize.requestMatchers("/api/admin/auth/**").hasAnyRole("ADMIN", "MARKETPLACE_ADMIN");
                if (localTestAuthEnabled) authorize.requestMatchers("/api/dev/test-auth/login").permitAll();
                authorize.requestMatchers("/api/internal/**").hasRole("SERVICE");
                authorize.anyRequest().authenticated();
            })
            .oauth2Login(oauth -> oauth
                .successHandler(oauthSuccessHandler)
                .failureHandler(oauthFailureHandler))
            .oauth2ResourceServer(resourceServer -> resourceServer
                .bearerTokenResolver(adminCookieTokenResolver)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
            .httpBasic(Customizer.withDefaults())
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .addLogoutHandler((request, response, authentication) -> {
                    ResponseCookie.ResponseCookieBuilder sessionCookie = ResponseCookie.from(sessionCookieName, "")
                        .httpOnly(true)
                        .secure(secureSessionCookie)
                        .sameSite("Lax")
                        .path(sessionCookiePath)
                        .maxAge(0);
                    if (!sessionCookieDomain.isBlank()) sessionCookie.domain(sessionCookieDomain);
                    response.addHeader("Set-Cookie", sessionCookie.build().toString());
                })
                .addLogoutHandler((request, response, authentication) -> accessTokenService.clearCookie(response))
                .logoutSuccessHandler((request, response, authentication) ->
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT)))
            .exceptionHandling(exceptionHandling -> exceptionHandling
                .authenticationEntryPoint((request, response, exception) ->
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED)));
        return http.build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
            new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /** Both services share one scoped double-submit cookie with identical path and browser attributes. */
    @Bean
    CsrfTokenRepository csrfTokenRepository(
        @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie
    ) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieName("SC-XSRF-TOKEN");
        repository.setHeaderName("X-XSRF-TOKEN");
        repository.setCookiePath("/");
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax").secure(secureCookie));
        return repository;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder adminPasswordEncoder(
        @Value("${app.admin-auth.bcrypt-strength:12}") int strength
    ) {
        if (strength < 10 || strength > 16) throw new IllegalStateException("Admin BCrypt strength must be between 10 and 16");
        return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(strength);
    }

    @Bean
    UserDetailsService internalUserDetailsService(
        PasswordEncoder passwordEncoder,
        @Value("${app.internal.marketplace-username}") String username,
        @Value("${app.internal.marketplace-password}") String password
    ) {
        UserDetails user = User.withUsername(username)
            .password(passwordEncoder.encode(password))
            .roles("SERVICE")
            .build();
        return new org.springframework.security.provisioning.InMemoryUserDetailsManager(user);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.frontend-origin}") String origin) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(origin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-XSRF-TOKEN"));
        configuration.setExposedHeaders(List.of("X-Page", "X-Page-Size", "X-Total-Elements", "X-Total-Pages",
            "X-Has-Next", "X-Has-Previous"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
