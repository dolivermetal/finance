package br.com.doliver.controller;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.Map;
import java.util.UUID;
import org.apache.http.HttpStatus;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import br.com.doliver.config.IntegrationTestConfig;

class AuthControllerTest extends IntegrationTestConfig {

    private static final String REGISTER_PATH = "/auth/register";

    private static final String LOGIN_PATH = "/auth/login";

    private static final String REFRESH_PATH = "/auth/refresh";

    private static final String LOGOUT_PATH = "/auth/logout";

    private static final String LOGIN_FIELD = "login";

    private static final String PASSWORD_FIELD = "password";

    private static final String NAME_FIELD = "name";

    @Test
    @DisplayName("Deve registrar uma credencial")
    void shouldRegisterCredential() {
        RestAssured.given()
            .contentType(ContentType.JSON)
            .body(Map.of(
                NAME_FIELD, "New User",
                LOGIN_FIELD, "new-" + UUID.randomUUID() + "@test.com",
                PASSWORD_FIELD, TEST_PASSWORD
            ))
            .when()
            .post(REGISTER_PATH)
            .then()
            .statusCode(HttpStatus.SC_CREATED);
    }

    @Test
    @DisplayName("Deve retornar conflito ao registrar login existente")
    void shouldReturnConflictWhenLoginAlreadyExists() {
        RestAssured.given()
            .contentType(ContentType.JSON)
            .body(Map.of(
                NAME_FIELD, "Duplicated",
                LOGIN_FIELD, userLogin,
                PASSWORD_FIELD, TEST_PASSWORD
            ))
            .when()
            .post(REGISTER_PATH)
            .then()
            .statusCode(HttpStatus.SC_CONFLICT);
    }

    @Test
    @DisplayName("Deve retornar BadRequest ao registrar senha curta")
    void shouldReturnBadRequestWhenPasswordIsTooShort() {
        RestAssured.given()
            .contentType(ContentType.JSON)
            .body(Map.of(
                NAME_FIELD, "Short Password",
                LOGIN_FIELD, "short-" + UUID.randomUUID() + "@test.com",
                PASSWORD_FIELD, "short"
            ))
            .when()
            .post(REGISTER_PATH)
            .then()
            .statusCode(HttpStatus.SC_BAD_REQUEST);
    }

    @Test
    @DisplayName("Deve autenticar e devolver access token e cookie de refresh")
    void shouldLogin() {
        final Response response = RestAssured.given()
            .contentType(ContentType.JSON)
            .body(Map.of(
                LOGIN_FIELD, userLogin,
                PASSWORD_FIELD, TEST_PASSWORD
            ))
            .when()
            .post(LOGIN_PATH);

        response.then()
            .statusCode(HttpStatus.SC_OK)
            .body("tokenType", Matchers.is("Bearer"))
            .body("expiresIn", Matchers.is(900));

        Assertions.assertAll(
            () -> Assertions.assertNotNull(response.jsonPath().getString("accessToken"), "Access token deve existir"),
            () -> Assertions.assertNotNull(response.getCookie(REFRESH_COOKIE_NAME), "Cookie de refresh deve existir")
        );
    }

    @Test
    @DisplayName("Deve retornar Unauthorized com senha inválida")
    void shouldReturnUnauthorizedWhenPasswordIsInvalid() {
        RestAssured.given()
            .contentType(ContentType.JSON)
            .body(Map.of(
                LOGIN_FIELD, userLogin,
                PASSWORD_FIELD, "wrong-password-123"
            ))
            .when()
            .post(LOGIN_PATH)
            .then()
            .statusCode(HttpStatus.SC_UNAUTHORIZED);
    }

    @Test
    @DisplayName("Deve retornar Unauthorized sem access token")
    void shouldReturnUnauthorizedWithoutAccessToken() {
        RestAssured.given()
            .when()
            .get("/accounts")
            .then()
            .statusCode(HttpStatus.SC_UNAUTHORIZED);
    }

    @Test
    @DisplayName("Deve retornar Forbidden no refresh sem header CSRF")
    void shouldReturnForbiddenWhenRefreshHasNoCsrfHeader() {
        RestAssured.given()
            .cookie(REFRESH_COOKIE_NAME, refreshToken)
            .when()
            .post(REFRESH_PATH)
            .then()
            .statusCode(HttpStatus.SC_FORBIDDEN);
    }

    @Test
    @DisplayName("Deve rotacionar o refresh token")
    void shouldRotateRefreshToken() {
        final Response response = givenWithRefreshCookie()
            .when()
            .post(REFRESH_PATH);

        response.then()
            .statusCode(HttpStatus.SC_OK)
            .body("tokenType", Matchers.is("Bearer"));

        final String rotatedToken = response.getCookie(REFRESH_COOKIE_NAME);
        Assertions.assertNotNull(rotatedToken, "Novo cookie de refresh deve existir");

        RestAssured.given()
            .cookie(REFRESH_COOKIE_NAME, rotatedToken)
            .header(CSRF_HEADER, CSRF_HEADER_VALUE)
            .when()
            .post(REFRESH_PATH)
            .then()
            .statusCode(HttpStatus.SC_OK);
    }

    @Test
    @DisplayName("Deve detectar reuso e revogar a família")
    void shouldRevokeFamilyWhenRefreshTokenIsReused() {
        final Response response = givenWithRefreshCookie()
            .when()
            .post(REFRESH_PATH);

        response.then()
            .statusCode(HttpStatus.SC_OK);

        final String rotatedToken = response.getCookie(REFRESH_COOKIE_NAME);

        RestAssured.given()
            .cookie(REFRESH_COOKIE_NAME, refreshToken)
            .header(CSRF_HEADER, CSRF_HEADER_VALUE)
            .when()
            .post(REFRESH_PATH)
            .then()
            .statusCode(HttpStatus.SC_UNAUTHORIZED);

        RestAssured.given()
            .cookie(REFRESH_COOKIE_NAME, rotatedToken)
            .header(CSRF_HEADER, CSRF_HEADER_VALUE)
            .when()
            .post(REFRESH_PATH)
            .then()
            .statusCode(HttpStatus.SC_UNAUTHORIZED);
    }

    @Test
    @DisplayName("Deve revogar o refresh token no logout")
    void shouldLogout() {
        givenWithRefreshCookie()
            .when()
            .post(LOGOUT_PATH)
            .then()
            .statusCode(HttpStatus.SC_NO_CONTENT);

        givenWithRefreshCookie()
            .when()
            .post(REFRESH_PATH)
            .then()
            .statusCode(HttpStatus.SC_UNAUTHORIZED);
    }
}
