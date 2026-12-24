package com.frontline.tickets.apitests.support;

import static io.restassured.RestAssured.given;

import com.frontline.tickets.apitests.model.ClaimRequest;
import io.restassured.response.Response;

/** The claim requests most tests send, without any assertion: each test asserts what it proves. */
public final class ClaimCalls {

  public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
  public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

  private ClaimCalls() {
  }

  public static Response claim(TicketTypeRef ticketType, ClaimAttempt attempt) {
    return given().spec(ApiSpecs.json())
        .header(IDEMPOTENCY_KEY, attempt.idempotencyKey())
        .body(new ClaimRequest(attempt.buyerEmail()))
        .when().post(Endpoints.CLAIMS, ticketType.eventId(), ticketType.ticketTypeId());
  }

  public static Response list(TicketTypeRef ticketType) {
    return given().spec(ApiSpecs.json())
        .when().get(Endpoints.CLAIMS, ticketType.eventId(), ticketType.ticketTypeId());
  }

  public static Response cancel(TicketTypeRef ticketType, long claimId) {
    return given().spec(ApiSpecs.json())
        .when().put(Endpoints.CANCELLATION,
            ticketType.eventId(), ticketType.ticketTypeId(), claimId);
  }

  /** Issues a claim that a test needs as a precondition, and returns its id. */
  public static long issued(TicketTypeRef ticketType) {
    return claim(ticketType, ClaimAttempt.fresh())
        .then().statusCode(201)
        .extract().jsonPath().getLong("id");
  }
}
