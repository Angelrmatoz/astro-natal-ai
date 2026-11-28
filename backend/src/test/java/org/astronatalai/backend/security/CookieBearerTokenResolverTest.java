package org.astronatalai.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CookieBearerTokenResolverTest {

    private final CookieBearerTokenResolver resolver = new CookieBearerTokenResolver("AUTH_TOKEN");

    @Test
    void ignoresTheSessionCookieOnPublicGeocodingSearch() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/geocoding/search");
        request.setCookies(new Cookie("AUTH_TOKEN", "stale-token"));

        assertThat(resolver.resolve(request)).isNull();
    }

    @Test
    void ignoresTheSessionCookieOnAuthAndHealthPaths() {
        MockHttpServletRequest login = new MockHttpServletRequest("POST", "/api/auth/login");
        login.setCookies(new Cookie("AUTH_TOKEN", "stale-token"));
        MockHttpServletRequest health = new MockHttpServletRequest("GET", "/actuator/health");
        health.setCookies(new Cookie("AUTH_TOKEN", "stale-token"));

        assertThat(resolver.resolve(login)).isNull();
        assertThat(resolver.resolve(health)).isNull();
    }

    @Test
    void keepsTheSessionCookieOnProtectedPaths() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/charts/me");
        request.setCookies(new Cookie("AUTH_TOKEN", "session-token"));

        assertThat(resolver.resolve(request)).isEqualTo("session-token");
    }
}
