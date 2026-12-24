package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;

import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.Endpoints;
import com.frontline.tickets.apitests.support.Fixtures;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** Entry criterion (TESTPLAN §9): the API is reachable and the suite can set up its own data. */
@Tag("smoke")
@DisplayName("Smoke: the API is up and the suite can create its own data")
class SmokeTest {

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @DisplayName("SMOKE-001 GET /api/events answers 200 JSON and lists an event this test created")
  void apiListsAnEventCreatedByThisTest() {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENTS)
        .then().statusCode(200)
        .contentType(startsWith(ContentType.JSON.toString()))
        .body("id", hasItem((int) eventId));
  }
}
