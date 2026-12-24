package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

import com.frontline.tickets.apitests.model.ClaimRequest;
import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.ClaimAttempt;
import com.frontline.tickets.apitests.support.ClaimCalls;
import com.frontline.tickets.apitests.support.Endpoints;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.TestData;
import com.frontline.tickets.apitests.support.TicketTypeRef;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

@Epic("Frontline Tickets API")
@Feature("Claims: refused requests")
@Tag("claims")
@DisplayName("Claims: invalid input and unknown ids are refused, and nothing is stored")
class ClaimValidationTest {

  private static final int CAPACITY = 5;
  private static final String KEY_FIELD = "fields.'Idempotency-Key'";

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-008 A claim without an Idempotency-Key: 400 naming the header, none stored")
  void claimWithoutAKeyIsRefused() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);

    given().spec(ApiSpecs.json()).body(new ClaimRequest(TestData.uniqueEmail()))
        .when().post(Endpoints.CLAIMS, ticketType.eventId(), ticketType.ticketTypeId())
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body(KEY_FIELD, equalTo("is required"));

    ClaimCalls.list(ticketType).then().body("$", empty());
  }

  @ParameterizedTest(name = "{0}: {2} characters")
  @CsvFileSource(resources = "/data/claim-keys-accepted.csv", numLinesToSkip = 1)
  @Tag("edge")
  @DisplayName("TC-CLM-009a A key at the length limits is accepted")
  void keyAtTheLengthLimitsIsAccepted(String scenario, String filler, int length) {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt attempt = new ClaimAttempt(filler.repeat(length), TestData.uniqueEmail());

    ClaimCalls.claim(ticketType, attempt).then().statusCode(201);
  }

  @ParameterizedTest(name = "{0}")
  @CsvFileSource(resources = "/data/claim-keys-rejected.csv", numLinesToSkip = 1)
  @Tag("edge")
  @DisplayName("TC-CLM-009b A key outside the limits: 400 naming the header, none stored")
  void keyOutsideTheLimitsIsRefused(String scenario, String filler, int length) {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt attempt = new ClaimAttempt(filler.repeat(length), TestData.uniqueEmail());

    ClaimCalls.claim(ticketType, attempt)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey("Idempotency-Key"));

    ClaimCalls.list(ticketType).then().body("$", empty());
  }

  @ParameterizedTest(name = "{0}")
  @CsvFileSource(resources = "/data/claim-emails-rejected.csv", numLinesToSkip = 1)
  @Tag("negative")
  @DisplayName("TC-CLM-010 An invalid buyer email: 400 naming buyerEmail, none stored")
  void invalidEmailIsRefused(String scenario, String buyerEmail) {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);

    ClaimCalls.claim(ticketType, ClaimAttempt.forBuyer(buyerEmail))
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey("buyerEmail"));

    ClaimCalls.list(ticketType).then().body("$", empty());
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-011a A claim under an unknown event: 404 NOT_FOUND")
  void claimUnderAnUnknownEventIsNotFound() {
    TicketTypeRef ownType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    TicketTypeRef unknownEvent = new TicketTypeRef(TestData.UNKNOWN_ID, ownType.ticketTypeId());

    ClaimCalls.claim(unknownEvent, ClaimAttempt.fresh())
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo("Event " + TestData.UNKNOWN_ID + " not found"));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-011b A claim for an unknown ticket type: 404 NOT_FOUND")
  void claimForAnUnknownTicketTypeIsNotFound() {
    long eventId = fixtures.createEvent();
    TicketTypeRef unknownType = new TicketTypeRef(eventId, TestData.UNKNOWN_ID);

    ClaimCalls.claim(unknownType, ClaimAttempt.fresh())
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo(
            "Ticket type " + TestData.UNKNOWN_ID + " not found for event " + eventId));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-014 GET an unknown claim: 404 naming the claim and its ticket type")
  void readOfAnUnknownClaimIsNotFound() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.CLAIM,
            ticketType.eventId(), ticketType.ticketTypeId(), TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo("Claim " + TestData.UNKNOWN_ID
            + " not found for ticket type " + ticketType.ticketTypeId()));
  }
}
