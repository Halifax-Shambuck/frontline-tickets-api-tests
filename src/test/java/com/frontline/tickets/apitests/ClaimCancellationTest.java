package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.ClaimCalls;
import com.frontline.tickets.apitests.support.Endpoints;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.Schemas;
import com.frontline.tickets.apitests.support.TestData;
import com.frontline.tickets.apitests.support.TicketTypeRef;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** Claims are never deleted: cancelling appends to their history, and repeating it is harmless. */
@Epic("Frontline Tickets API")
@Feature("Claims: cancellation and history")
@Tag("claims")
@DisplayName("Claims: cancellation keeps history and is safe to repeat")
class ClaimCancellationTest {

  private static final int CAPACITY = 5;

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("positive")
  @DisplayName("TC-CLM-015 PUT cancellation: 200, CANCELLED, history ISSUED then CANCELLED")
  void cancellationAppendsToTheHistory() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    long claimId = ClaimCalls.issued(ticketType);

    ClaimCalls.cancel(ticketType, claimId)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("claim.json"))
        .body("id", equalTo((int) claimId))
        .body("status", equalTo("CANCELLED"))
        .body("history.status", contains("ISSUED", "CANCELLED"));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-CLM-016 Cancelling twice: the same 200 body, and history stays at 2 entries")
  void repeatedCancellationChangesNothing() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    long claimId = ClaimCalls.issued(ticketType);
    Response first = ClaimCalls.cancel(ticketType, claimId);

    Response repeat = ClaimCalls.cancel(ticketType, claimId);

    repeat.then().statusCode(200).body("history", hasSize(2));
    assertEquals(first.jsonPath().getMap(""), repeat.jsonPath().getMap(""));
    given().spec(ApiSpecs.json())
        .when().get(Endpoints.CLAIM, ticketType.eventId(), ticketType.ticketTypeId(), claimId)
        .then().body("history.status", contains("ISSUED", "CANCELLED"));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-017 Cancelling an unknown claim: 404 NOT_FOUND")
  void cancellationOfAnUnknownClaimIsNotFound() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);

    ClaimCalls.cancel(ticketType, TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-CLM-020 After its ticket type is deleted, the claims endpoint answers 404")
  void claimsOfADeletedTicketTypeAreNotFound() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimCalls.issued(ticketType);

    given().spec(ApiSpecs.json())
        .when().delete(Endpoints.TICKET_TYPE, ticketType.eventId(), ticketType.ticketTypeId())
        .then().statusCode(204);

    ClaimCalls.list(ticketType)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo("Ticket type " + ticketType.ticketTypeId()
            + " not found for event " + ticketType.eventId()));
  }
}
