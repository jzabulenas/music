package com.example.demo.e2e;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("e2e")
class GenerationLimitE2ETest extends E2ESupport {

  @Test
  void me_forNewUser_returnsUserRoleAndFiveRemainingRequests() {
    RequestSpecification spec = login(uniqueEmail());

    spec
      .get("/api/v1/me")
      .then()
      .statusCode(200)
      .body("role", equalTo("USER"))
      .body("remainingRequests", equalTo(5));
  }

  @Test
  void me_afterOneGeneration_returnsFourRemainingRequests() {
    RequestSpecification spec = login(uniqueEmail());
    addLikedArtists(spec, "Radiohead", "Portishead", "Massive Attack");

    spec.post("/api/v1/recommendations/generate").then().statusCode(200);

    spec
      .get("/api/v1/me")
      .then()
      .statusCode(200)
      .body("role", equalTo("USER"))
      .body("remainingRequests", equalTo(4));
  }

  @Test
  void generate_afterFiveGenerations_returns429() {
    RequestSpecification spec = login(uniqueEmail());
    addLikedArtists(spec, "Radiohead", "Portishead", "Massive Attack");

    for (int i = 0; i < 5; i++) {
      spec.post("/api/v1/recommendations/generate").then().statusCode(200);
    }

    spec.post("/api/v1/recommendations/generate").then().statusCode(429);
  }

  @Test
  void generate_whenGlobalDailyLimitReached_returns429WithoutTouchingUserQuota() {
    String email = uniqueEmail();
    String otherEmail = uniqueEmail();
    RequestSpecification spec = login(email);

    // A second user absorbs the inserted generations, so the 429 must come from
    // the global check rather than the per-user one.
    login(otherEmail);
    addLikedArtists(spec, "Radiohead", "Portishead", "Massive Attack");

    // Mirrors `RECOMMENDATION_GLOBAL_DAILY_LIMIT` in `docker-compose.e2e.yml` -
    // keep the two in sync. Reaching the cap by inserting rows directly spends
    // no AI calls; rows land on top of whatever earlier tests generated, which
    // only pushes the count further past the cap.
    int globalLimit = Integer.parseInt(
      System.getenv().getOrDefault("RECOMMENDATION_GLOBAL_DAILY_LIMIT", "2000")
    );
    long otherUserId = findUserId(otherEmail);

    insertGenerationRequests(otherUserId, globalLimit);

    try {
      spec.post("/api/v1/recommendations/generate").then().statusCode(429);

      // The rejected generation recorded nothing against the caller's own quota.
      spec
        .get("/api/v1/me")
        .then()
        .statusCode(200)
        .body("remainingRequests", equalTo(5));
    } finally {
      deleteGenerationRequests(otherUserId);
    }
  }

  @Test
  void generate_asAdmin_generatesUnlimitedAndMeReturnsNullRemainingRequests() {
    String email = uniqueEmail();
    RequestSpecification spec = login(email);
    addLikedArtists(spec, "Radiohead", "Portishead", "Massive Attack");

    promoteToAdmin(email);

    spec
      .get("/api/v1/me")
      .then()
      .statusCode(200)
      .body("role", equalTo("ADMIN"))
      .body("remainingRequests", nullValue());

    for (int i = 0; i < 6; i++) {
      spec.post("/api/v1/recommendations/generate").then().statusCode(200);
    }
  }
}
