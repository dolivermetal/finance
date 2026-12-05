package br.com.doliver.controller;

import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.doliver.domain.Person;
import br.com.doliver.dto.form.LoginForm;
import br.com.doliver.dto.form.RegisterForm;
import br.com.doliver.dto.response.PersonResponse;
import br.com.doliver.dto.response.TokenResponse;
import br.com.doliver.security.JwtService;
import br.com.doliver.security.RefreshCookieService;
import br.com.doliver.service.AuthService;
import br.com.doliver.service.AuthSession;
import br.com.doliver.service.exception.InvalidCredentialsException;
import br.com.doliver.service.exception.LoginAlreadyExistsException;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AuthController {

    private static final String CSRF_HEADER = "X-Requested-With";

    private static final String CSRF_HEADER_VALUE = "XMLHttpRequest";

    private static final String REFRESH_COOKIE = "${security.refresh-cookie.name}";

    private static final String EXCEPTION_LOG = "msg=exception, e.type={}, e.message={}";

    private final AuthService authService;

    private final JwtService jwtService;

    private final RefreshCookieService refreshCookieService;

    @PostMapping("/register")
    public ResponseEntity<PersonResponse> register(@RequestBody final RegisterForm form) {
        try {
            log.info("msg=register credential, login={}", form.getLogin());
            final Person person = this.authService.register(form.getName(), form.getLogin(), form.getPassword());
            return ResponseEntity.status(HttpStatus.CREATED).body(new PersonResponse(person));
        } catch (IllegalArgumentException e) {
            log.error("msg=invalid registration, e.message={}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (LoginAlreadyExistsException e) {
            log.error("msg=login already exists, login={}", form.getLogin());
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        } catch (Exception e) {
            log.error(EXCEPTION_LOG, e.getClass().toString(), e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(
        @RequestBody final LoginForm form,
        final HttpServletResponse response) {

        try {
            log.info("msg=login, login={}", form.getLogin());
            final AuthSession session = this.authService.login(form.getLogin(), form.getPassword());
            response.addHeader(HttpHeaders.SET_COOKIE, this.refreshCookieService.create(session.refreshToken()).toString());
            return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(this.tokenResponse(session));
        } catch (InvalidCredentialsException e) {
            log.warn("msg=invalid credentials, login={}", form.getLogin());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        } catch (IllegalArgumentException e) {
            log.error("msg=invalid login, e.message={}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error(EXCEPTION_LOG, e.getClass().toString(), e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
        @CookieValue(name = REFRESH_COOKIE, required = false) final String refreshToken,
        @RequestHeader(name = CSRF_HEADER, required = false) final String requestedWith,
        final HttpServletResponse response) {

        if (!isValidCsrfRequest(requestedWith)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            final Optional<AuthSession> session = this.authService.refresh(refreshToken);
            if (session.isEmpty()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }

            response.addHeader(HttpHeaders.SET_COOKIE,
                this.refreshCookieService.create(session.get().refreshToken()).toString());
            return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(this.tokenResponse(session.get()));
        } catch (Exception e) {
            log.error(EXCEPTION_LOG, e.getClass().toString(), e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
        @CookieValue(name = REFRESH_COOKIE, required = false) final String refreshToken,
        @RequestHeader(name = CSRF_HEADER, required = false) final String requestedWith,
        final HttpServletResponse response) {

        if (!isValidCsrfRequest(requestedWith)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            this.authService.logout(refreshToken);
            response.addHeader(HttpHeaders.SET_COOKIE, this.refreshCookieService.clear().toString());
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            log.error(EXCEPTION_LOG, e.getClass().toString(), e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    private TokenResponse tokenResponse(final AuthSession session) {
        final String accessToken = this.jwtService.createAccessToken(session.personCode());
        return new TokenResponse(accessToken, this.jwtService.accessTokenTtlSeconds());
    }

    private boolean isValidCsrfRequest(final String requestedWith) {
        return CSRF_HEADER_VALUE.equals(requestedWith);
    }
}
