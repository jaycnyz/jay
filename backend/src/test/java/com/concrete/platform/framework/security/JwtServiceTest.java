package com.concrete.platform.framework.security;

import com.concrete.platform.framework.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    @Test
    void rejectsMissingShortAndPlaceholderSecrets() {
        AppProperties blank = new AppProperties();
        blank.getJwt().setSecret("");
        assertThatThrownBy(() -> new JwtService(blank)).isInstanceOf(IllegalStateException.class);

        AppProperties shortSecret = new AppProperties();
        shortSecret.getJwt().setSecret("too-short");
        assertThatThrownBy(() -> new JwtService(shortSecret)).isInstanceOf(IllegalStateException.class);

        AppProperties placeholder = new AppProperties();
        placeholder.getJwt().setSecret("concrete-platform-dev-jwt-secret-change-me-in-production-2026!");
        assertThatThrownBy(() -> new JwtService(placeholder)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void generatesTokenWithTokenVersionClaim() {
        AppProperties properties = new AppProperties();
        properties.getJwt().setSecret("unit-test-jwt-secret-for-jwt-service-0123456789");
        JwtService jwtService = new JwtService(properties);
        LoginUser user = new LoginUser(9L, "tester", "hash", "测试用户", 1L, 2L, 2L, true,
                List.of("SITE_VIEWER"), Set.of("system:user:list"), "SITE", 3L, false);
        JwtService.TokenInfo tokenInfo = jwtService.generate(user);
        var claims = jwtService.parse(tokenInfo.value());
        assertThat(claims.getSubject()).isEqualTo("9");
        assertThat(((Number) claims.get(JwtService.CLAIM_TOKEN_VERSION)).longValue()).isEqualTo(3L);
        assertThat(claims.getId()).isEqualTo(tokenInfo.jti());
    }
}
