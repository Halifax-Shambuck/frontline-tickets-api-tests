package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.ClaimAttempt;
import com.frontline.tickets.apitests.support.ClaimCalls;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.Schemas;
import com.frontline.tickets.apitests.support.TestData;
import com.frontline.tickets.apitests.support.TicketTypeRef;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

@Epic("Frontline Tickets API")
@Feature("Claims")
@Tag("claims")
@DisplayName("Claims: issuing and reading tickets")
class ClaimsTest {

  private static final int CAPACITY = 5;

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("positive")
  @Severity(SeverityLevel.BLOCKER)
  @DisplayName("TC-CLM-001 POST claims a ticket: 201, Location to it, ISSUED with one history entry")
  void claimIssuesATicket() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt attempt = ClaimAttempt.fresh();

    Response created = ClaimCalls.claim(ticketType, attempt);

    created.then().statusCode(201).contentType(ContentType.JSON)
        .header(ClaimCalls.IDEMPOTENT_REPLAYED, nullValue())
        .body(Schemas.matches("claim.json"))
        .body("eventId", equalTo((int) ticketType.eventId()))
        .body("ticketTypeId", equalTo((int) ticketType.ticketTypeId()))
        .body("buyerEmail", equalTo(attempt.buyerEmail()))
        .body("status", equalTo("ISSUED"))
        .body("history.status", contains("ISSUED"));
    long claimId = created.jsonPath().getLong("id");
    assertEquals(ticketType.claimLocation(claimId), created.header("Location"));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-CLM-001b The Location of a new claim leads to that claim")
  void locationOfANewClaimLeadsToIt() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    Response created = ClaimCalls.claim(ticketType, ClaimAttempt.fresh());

    given().spec(ApiSpecs.json())
        .when().get(created.header("Location"))
        .then().statusCode(200)
        .body("id", equalTo(created.jsonPath().getInt("id")));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-CLM-002 An email in mixed case is stored lowercased")
  void mixedCaseEmailIsStoredLowercased() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    String mixedCase = "Ama." + TestData.shortId() + "@Example.COM";

    ClaimCalls.claim(ticketType, ClaimAttempt.forBuyer(mixedCase))
        .then().statusCode(201)
        .body("buyerEmail", equalTo(mixedCase.toLowerCase(Locale.ROOT)));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-CLM-012 GET a claim: 200 with the same body the 201 returned")
  void readReturnsTheClaimAsIssued() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    Response created = ClaimCalls.claim(ticketType, ClaimAttempt.fresh());

    Response read = given().spec(ApiSpecs.json()).get(created.header("Location"));

    read.then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("claim.json"));
    assertEquals(created.jsonPath().getMap(""), read.jsonPath().getMap(""));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-CLM-013 GET the list: 200 with the type's claims, oldest first")
  void listReturnsClaimsOldestFirst() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    long first = ClaimCalls.issued(ticketType);
    long second = ClaimCalls.issued(ticketType);

    ClaimCalls.list(ticketType)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("claim-list.json"))
        .body("$", hasSize(2))
        .body("id", contains((int) first, (int) second));
  }
}
