package br.com.doliver.config;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.Map;
import java.util.UUID;
import org.apache.logging.log4j.internal.annotation.SuppressFBWarnings;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import br.com.doliver.ApiApplication;

@ContextConfiguration(classes = ApiApplication.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// @AutoConfigureWireMock(port = 0)
@ActiveProfiles("test")
public class IntegrationTestConfig {

    private static final int HTTP_CREATED = 201;

    private static final int HTTP_OK = 200;

    protected static final String TEST_PASSWORD = "test-password-123";

    protected static final String REFRESH_COOKIE_NAME = "finance_refresh_test";

    protected static final String CSRF_HEADER = "X-Requested-With";

    protected static final String CSRF_HEADER_VALUE = "XMLHttpRequest";

    @LocalServerPort
    private Integer port;

    protected String userLogin;

    protected String accessToken;

    protected String refreshToken;

    @BeforeEach
    @SuppressFBWarnings
    public void before() {
        RestAssured.port = this.port;
        this.userLogin = "user-" + UUID.randomUUID() + "@test.com";
        this.registerUser();
        this.loginUser();
    }

    protected RequestSpecification givenAuthenticated() {
        return RestAssured.given()
            .header("Authorization", "Bearer " + this.accessToken);
    }

    protected RequestSpecification givenWithRefreshCookie() {
        return RestAssured.given()
            .cookie(REFRESH_COOKIE_NAME, this.refreshToken)
            .header(CSRF_HEADER, CSRF_HEADER_VALUE);
    }

    protected String register(final String login) {
        final Response response = RestAssured.given()
            .contentType("application/json")
            .body(Map.of(
                "name", "Integration Test",
                "login", login,
                "password", TEST_PASSWORD
            ))
            .when()
            .post("/auth/register");

        if (response.statusCode() != HTTP_CREATED) {
            throw new IllegalStateException("register failed with status " + response.statusCode());
        }
        return response.jsonPath().getString("code");
    }

    protected void registerUser() {
        this.register(this.userLogin);
    }

    protected void loginUser() {
        final Response response = RestAssured.given()
            .contentType("application/json")
            .body(Map.of(
                "login", this.userLogin,
                "password", TEST_PASSWORD
            ))
            .when()
            .post("/auth/login");

        if (response.statusCode() != HTTP_OK) {
            throw new IllegalStateException("login failed with status " + response.statusCode());
        }

        this.accessToken = response.jsonPath().getString("accessToken");
        this.refreshToken = response.getCookie(REFRESH_COOKIE_NAME);
    }
}
