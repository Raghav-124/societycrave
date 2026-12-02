package com.oursociety.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigurationTest {
    private static final String ISSUER = "http://localhost:8082";
    private static final String MARKETPLACE_AUDIENCE = "societycrave-marketplace";
    private static final String IDENTITY_AUDIENCE = "societycrave-identity-admin";

    private final SecretKey key = new SecretKeySpec(new byte[32], "HmacSHA256");
    private final JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    private final JwtDecoder decoder = new JwtConfiguration().marketplaceJwtDecoder(key, ISSUER, MARKETPLACE_AUDIENCE);

    @Test
    void acceptsAValidMarketplaceAudience() {
        assertThat(decoder.decode(token(List.of(MARKETPLACE_AUDIENCE))).getAudience())
            .contains(MARKETPLACE_AUDIENCE);
    }

    @Test
    void rejectsATokenForIdentityOnly() {
        assertThatThrownBy(() -> decoder.decode(token(List.of(IDENTITY_AUDIENCE))))
            .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsATokenWithoutAudience() {
        assertThatThrownBy(() -> decoder.decode(token(null)))
            .isInstanceOf(JwtException.class);
    }

    private String token(List<String> audiences) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
            .issuer(ISSUER)
            .subject("00000000-0000-4000-8000-000000000001")
            .issuedAt(now)
            .expiresAt(now.plusSeconds(120));
        if (audiences != null) claimsBuilder.audience(audiences);
        return encoder.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(), claimsBuilder.build())).getTokenValue();
    }
}
