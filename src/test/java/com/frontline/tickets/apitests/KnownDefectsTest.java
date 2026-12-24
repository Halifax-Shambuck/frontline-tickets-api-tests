package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.matchesPattern;

import com.frontline.tickets.apitests.model.TicketTypeRequest;
import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.Endpoints;
import com.frontline.tickets.apitests.support.Fixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Issue;
import java.math.BigDecimal;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * Each test asserts what the contract promises, where the API was found to differ (TESTPLAN §8).
 * They are disabled with the defect id so they show as skipped known defects in the report instead
 * of failing every build; remove {@code @Disabled} when the API is fixed. Each was run once
 * enabled to confirm it fails today.
 */
@Epic("Frontline Tickets API")
@Feature("Known contract defects")
@Tag("known-defect")
@DisplayName("Known contract defects: what the contract promises")
class KnownDefectsTest {

  // RFC 3339 date-time ends with Z or a +hh:mm / -hh:mm offset.
  private static final String RFC3339_OFFSET = ".*(Z|[+-]\\d{2}:\\d{2})$";

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Issue("DEF-1")
  @Disabled("DEF-1: startsAt is returned without a timezone offset")
  @DisplayName("DEF-1 startsAt is an RFC 3339 date-time with an offset")
  void startsAtCarriesAnOffset() {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, eventId)
        .then().statusCode(200)
        .body("startsAt", matchesPattern(RFC3339_OFFSET));
  }

  @Test
  @Issue("DEF-2")
  @Disabled("DEF-2: malformed JSON gets Spring's default 400 body, not ApiError")
  @DisplayName("DEF-2 malformed JSON is refused with a 400 ApiError")
  void malformedJsonIsAnApiError() {
    given().spec(ApiSpecs.json()).body("{\"name\":")
        .when().post(Endpoints.EVENTS)
        .then().spec(ApiErrors.apiError(400));
  }

  @Test
  @Issue("DEF-3")
  @Disabled("DEF-3: capacity is optional in the contract, but leaving it out gives a 400")
  @DisplayName("DEF-3 a ticket type without capacity is accepted, as the contract allows")
  void ticketTypeWithoutCapacityIsAccepted() {
    long eventId = fixtures.createEvent();
    TicketTypeRequest noCapacity = new TicketTypeRequest("No limit", BigDecimal.TEN, null);

    given().spec(ApiSpecs.json()).body(noCapacity)
        .when().post(Endpoints.TICKET_TYPES, eventId)
        .then().statusCode(201);
  }

  @Test
  @Issue("DEF-4")
  @Disabled("DEF-4: a non-numeric id gets Spring's default 400 body, not ApiError")
  @DisplayName("DEF-4 a non-numeric event id is refused with a 400 ApiError")
  void nonNumericIdIsAnApiError() {
    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, "abc")
        .then().spec(ApiErrors.apiError(400));
  }
}
