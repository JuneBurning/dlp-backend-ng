package com.dlp.platform.platformmgmt.auth.jwt;

import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JWT 签发/校验单元测试（HS256 回环、篡改、refresh token 哈希）。 */
class JwtTokenServiceTest {

    private final JwtTokenService jwt = new JwtTokenService(
            new AuthProperties("dlp-platform-secret-change-me-please-32bytes", 3600, 86400, List.of(), null, null, null),
            new ObjectMapper());

    @Test
    void roundTrip_preservesClaims() {
        String token = jwt.issueAccessToken("u1", "t1", "alice", List.of("admin", "analyst"));

        var claims = jwt.parseAccessToken(token);
        assertThat(claims.get("userId")).isEqualTo("u1");
        assertThat(claims.get("tenantId")).isEqualTo("t1");
        assertThat(claims.get("username")).isEqualTo("alice");
        assertThat(JwtTokenService.extractRoles(claims)).containsExactly("admin", "analyst");
    }

    @Test
    void tamperedSignature_rejected() {
        String token = jwt.issueAccessToken("u1", "t1", "alice", List.of());
        assertThatThrownBy(() -> jwt.parseAccessToken(token + "X"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void malformedToken_rejected() {
        assertThatThrownBy(() -> jwt.parseAccessToken("not.a.valid.jwt"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void foreignSecret_rejected() {
        String token = jwt.issueAccessToken("u1", "t1", "alice", List.of());
        JwtTokenService other = new JwtTokenService(
                new AuthProperties("a-different-secret-key-also-32bytes-min", 3600, 86400, List.of(), null, null, null),
                new ObjectMapper());
        assertThatThrownBy(() -> other.parseAccessToken(token))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refreshTokenHash_isStableAndDistinct() {
        String a = jwt.issueRefreshTokenValue();
        String b = jwt.issueRefreshTokenValue();
        assertThat(a).isNotEqualTo(b);
        assertThat(jwt.hashRefreshToken(a)).isEqualTo(jwt.hashRefreshToken(a));
        assertThat(jwt.hashRefreshToken(a)).isNotEqualTo(jwt.hashRefreshToken(b));
    }
}
