package br.com.doliver.security;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshCookieService {

    private final String cookieName;

    private final boolean secure;

    private final String sameSite;

    private final String path;

    private final Duration maxAge;

    public RefreshCookieService(
        @Value("${security.refresh-cookie.name:__Secure-finance_refresh}") final String cookieName,
        @Value("${security.refresh-cookie.secure:true}") final boolean secure,
        @Value("${security.refresh-cookie.same-site:Strict}") final String sameSite,
        @Value("${security.refresh-cookie.path:/auth}") final String path,
        @Value("${security.jwt.refresh-ttl:PT168H}") final Duration maxAge) {
        this.cookieName = cookieName;
        this.secure = secure;
        this.sameSite = sameSite;
        this.path = path;
        this.maxAge = maxAge;
    }

    public ResponseCookie create(final String token) {
        return ResponseCookie.from(this.cookieName, token)
            .httpOnly(true)
            .secure(this.secure)
            .sameSite(this.sameSite)
            .path(this.path)
            .maxAge(this.maxAge)
            .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(this.cookieName, "")
            .httpOnly(true)
            .secure(this.secure)
            .sameSite(this.sameSite)
            .path(this.path)
            .maxAge(Duration.ZERO)
            .build();
    }
}
