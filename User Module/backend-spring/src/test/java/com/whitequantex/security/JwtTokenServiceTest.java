package com.whitequantex.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JwtTokenService unit tests")
class JwtTokenServiceTest {

    private static final String VALID_SECRET = "test-only-hs256-signing-key-at-least-32-bytes";

    @Test
    @DisplayName("Should generate a valid token containing userId, email, and uppercased role")
    void shouldGenerateValidTokenWithClaims() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 60_000);
        UUID userId = UUID.randomUUID();

        String token = service.generateToken(userId, "investor@whitequantex.com", "founder");

        assertThat(token).isNotBlank();
        assertThat(service.validateToken(token)).isTrue();
        assertThat(service.getUserIdFromToken(token)).isEqualTo(userId);
        assertThat(service.getEmailFromToken(token)).isEqualTo("investor@whitequantex.com");
        assertThat(service.getRoleFromToken(token)).isEqualTo("FOUNDER");
    }

    @Test
    @DisplayName("Should default role claim to INVESTOR when role is null")
    void shouldDefaultRoleToInvestorWhenNull() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 60_000);

        String token = service.generateToken(UUID.randomUUID(), "user@whitequantex.com", null);

        assertThat(service.getRoleFromToken(token)).isEqualTo("INVESTOR");
    }

    @Test
    @DisplayName("Should reject expired tokens")
    void shouldRejectExpiredToken() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, -1_000);

        String expiredToken = service.generateToken(UUID.randomUUID(), "user@whitequantex.com", "INVESTOR");

        assertThat(service.validateToken(expiredToken)).isFalse();
    }

    @Test
    @DisplayName("Should reject tokens signed with a different secret")
    void shouldRejectTokenWithWrongSignature() {
        JwtTokenService issuer = new JwtTokenService(VALID_SECRET, 60_000);
        JwtTokenService verifier = new JwtTokenService("another-valid-hs256-signing-key-32-bytes-long", 60_000);

        String token = issuer.generateToken(UUID.randomUUID(), "user@whitequantex.com", "ADMIN");

        assertThat(verifier.validateToken(token)).isFalse();
    }

    @Test
    @DisplayName("Should reject malformed, blank, or null tokens")
    void shouldRejectInvalidTokens() {
        JwtTokenService service = new JwtTokenService(VALID_SECRET, 60_000);

        assertThat(service.validateToken("not.a.jwt")).isFalse();
        assertThat(service.validateToken("")).isFalse();
        assertThat(service.validateToken(null)).isFalse();
    }

    @Test
    @DisplayName("Should fail fast when secret is null, blank, or shorter than 32 bytes")
    void shouldFailFastOnWeakSecret() {
        assertThatThrownBy(() -> new JwtTokenService(null, 60_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");

        assertThatThrownBy(() -> new JwtTokenService("   ", 60_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");

        assertThatThrownBy(() -> new JwtTokenService("too-short-secret", 60_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
