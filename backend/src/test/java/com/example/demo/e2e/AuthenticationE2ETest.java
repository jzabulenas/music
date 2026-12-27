package com.example.demo.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("e2e")
class AuthenticationE2ETest extends E2ESupport {

  @Test
  void ottGenerate_sendsEmailToRecipient() {
    String email = uniqueEmail();

    RestAssured.given()
      .baseUri(BASE_URL)
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    RestAssured.given()
      .baseUri(MAILPIT_URL)
      .queryParam("query", "to:" + email)
      .get("/api/v1/search")
      .then()
      .statusCode(200)
      .body("messages", hasSize(1))
      .body("messages[0].To[0].Address", equalTo(email));
  }

  @Test
  void login_withTokenFromEmail_createsSession() {
    RequestSpecification spec = login(uniqueEmail());

    spec.get("/api/v1/me").then().statusCode(200);
  }

  @Test
  void logout_invalidatesSession() {
    RequestSpecification spec = login(uniqueEmail());

    spec
      .contentType(ContentType.URLENC)
      .redirects()
      .follow(false)
      .post("/logout")
      .then()
      .statusCode(200);

    spec.redirects().follow(false).get("/api/v1/me").then().statusCode(302);
  }

  @Test
  void ottGenerate_withMalformedEmail_returns400() {
    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", "not-an-email")
      .post("/ott/generate")
      .then()
      .statusCode(400);
  }

  @Test
  void ottGenerate_withBlankUsername_returns400() {
    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", " ")
      .post("/ott/generate")
      .then()
      .statusCode(400);
  }

  @Test
  void ottGenerate_withEmailLongerThan255Characters_returns400() {
    String email = "a".repeat(252) + "@x.co";

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(400);
  }

  @Test
  void ottGenerate_with255CharacterEmail_sendsEmail() {
    // 8 random characters + 242 `a`s + `@x.co` = exactly 255: the boundary the
    // `one_time_tokens.username` column covers since V5, so a valid email of
    // this length must still receive its magic link. The random prefix keeps
    // the address unique per run - Mailpit retains messages across runs and
    // the search below asserts an exact count.
    String email =
      UUID.randomUUID().toString().substring(0, 8) + "a".repeat(242) + "@x.co";

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    RestAssured.given()
      .baseUri(MAILPIT_URL)
      .queryParam("query", "to:" + email)
      .get("/api/v1/search")
      .then()
      .statusCode(200)
      .body("messages", hasSize(1))
      .body("messages[0].To[0].Address", equalTo(email));
  }

  @Test
  void ottGenerate_withSameEmailInsideCooldown_returns429AndSendsNoSecondEmail() {
    String email = uniqueEmail();

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(429)
      .header("Retry-After", notNullValue());

    // The rejected request must not have sent a second email.
    RestAssured.given()
      .baseUri(MAILPIT_URL)
      .queryParam("query", "to:" + email)
      .get("/api/v1/search")
      .then()
      .statusCode(200)
      .body("messages", hasSize(1));
  }

  @Test
  void ottGenerate_withDifferentEmailInsideCooldown_sendsEmail() {
    String firstEmail = uniqueEmail();
    String secondEmail = uniqueEmail();

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", firstEmail)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("username", secondEmail)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    for (String email : new String[] { firstEmail, secondEmail }) {
      RestAssured.given()
        .baseUri(MAILPIT_URL)
        .queryParam("query", "to:" + email)
        .get("/api/v1/search")
        .then()
        .statusCode(200)
        .body("messages", hasSize(1));
    }
  }

  @Test
  void ottGenerate_withRepeatedMalformedEmail_returns400Not429() {
    // Validation runs before the cooldown filter, so a malformed address never
    // claims a cooldown slot: repeating it keeps returning 400, not 429.
    for (int i = 0; i < 2; i++) {
      unauthenticated()
        .contentType(ContentType.URLENC)
        .formParam("username", "not-an-email")
        .post("/ott/generate")
        .then()
        .statusCode(400);
    }
  }

  @Test
  void logout_withoutCsrfToken_isRejected() {
    RestAssured.given()
      .baseUri(BASE_URL)
      .cookie("SESSION", sessionCookie(uniqueEmail()))
      .contentType(ContentType.URLENC)
      .redirects()
      .follow(false)
      .post("/logout")
      .then()
      .statusCode(403);
  }

  @Test
  void login_withInvalidToken_redirectsToError() {
    unauthenticated()
      .contentType(ContentType.URLENC)
      .formParam("token", UUID.randomUUID().toString())
      .post("/login/ott")
      .then()
      .statusCode(302)
      .header("Location", containsString("error"));
  }

  @Test
  void protectedEndpoint_withoutSession_redirects() {
    unauthenticated().get("/api/v1/me").then().statusCode(302);
  }

  @Test
  void login_setsPersistentSessionCookie() {
    String email = uniqueEmail();

    RestAssured.given()
      .baseUri(BASE_URL)
      .contentType(ContentType.URLENC)
      .formParam("username", email)
      .post("/ott/generate")
      .then()
      .statusCode(200);

    String messageId = RestAssured.given()
      .baseUri(MAILPIT_URL)
      .queryParam("query", "to:" + email)
      .get("/api/v1/search")
      .then()
      .statusCode(200)
      .extract()
      .<String>path("messages[0].ID");

    String body = RestAssured.given()
      .baseUri(MAILPIT_URL)
      .get("/api/v1/message/" + messageId)
      .then()
      .statusCode(200)
      .extract()
      .<String>path("HTML");

    Matcher m = Pattern.compile("token=([a-f0-9\\-]{36})").matcher(body);

    if (!m.find()) {
      throw new AssertionError("Token not found in email body: " + body);
    }

    String token = m.group(1);

    String setCookie = RestAssured.given()
      .baseUri(BASE_URL)
      .contentType(ContentType.URLENC)
      .formParam("token", token)
      .redirects()
      .follow(false)
      .post("/login/ott")
      .then()
      .statusCode(302)
      .extract()
      .header("Set-Cookie");

    assertThat(setCookie, containsString("SESSION="));
    assertThat(setCookie, containsString("Max-Age=604800"));
  }

  @Test
  void authenticatedRequest_refreshesSessionCookieMaxAge() {
    RequestSpecification spec = login(uniqueEmail());

    String setCookie = spec
      .redirects()
      .follow(false)
      .get("/api/v1/me")
      .then()
      .statusCode(200)
      .extract()
      .header("Set-Cookie");

    assertThat(setCookie, containsString("SESSION="));
    assertThat(setCookie, containsString("Max-Age=604800"));
  }
}
