package com.oursociety.config;

import com.oursociety.security.CookieBearerTokenResolver;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import com.oursociety.security.AdminSessionValidationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/** Applies JWT authentication to Marketplace and keeps administrator routes backend-authorized. */
@Configuration
public class SecurityConfig {
    private final Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter;
    private final CookieBearerTokenResolver bearerTokenResolver;
    private final AdminSessionValidationFilter adminSessionValidationFilter;

    public SecurityConfig(
        Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter,
        CookieBearerTokenResolver bearerTokenResolver,
        AdminSessionValidationFilter adminSessionValidationFilter
    ) {
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
        this.bearerTokenResolver = bearerTokenResolver;
        this.adminSessionValidationFilter = adminSessionValidationFilter;
    }

    @Bean
    SecurityFilterChain filterChain(
        HttpSecurity http,
        CsrfTokenRepository csrfTokens
    ) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokens)
                .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                // Provider webhooks have no browser token; their raw-body HMAC is their authentication.
                .ignoringRequestMatchers("/api/payments/webhook/razorpay"))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/", "/error", "/api/health", "/api/payments/webhook/razorpay").permitAll()
                .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "MARKETPLACE_ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(resourceServer -> resourceServer
                .bearerTokenResolver(bearerTokenResolver)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
            .addFilterAfter(adminSessionValidationFilter, BearerTokenAuthenticationFilter.class)
            .exceptionHandling(exceptionHandling -> exceptionHandling
                .authenticationEntryPoint((request, response, exception) ->
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED)));
        return http.build();
    }

    /** Uses the same app-scoped cookie contract as Identity so the same-origin Angular client has one token. */
    @Bean
    CsrfTokenRepository csrfTokenRepository(@Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieName("SC-XSRF-TOKEN");
        repository.setHeaderName("X-XSRF-TOKEN");
        repository.setCookiePath("/");
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax").secure(secureCookie));
        return repository;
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
