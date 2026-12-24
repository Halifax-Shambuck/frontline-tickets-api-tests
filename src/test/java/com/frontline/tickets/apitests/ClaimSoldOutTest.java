package com.frontline.tickets.apitests;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ClaimAttempt;
import com.frontline.tickets.apitests.support.ClaimCalls;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.Parallel;
import com.frontline.tickets.apitests.support.TicketTypeRef;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.response.Response;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** A ticket type must never issue more tickets than its capacity. */
@Epic("Frontline Tickets API")
@Feature("Claims: sold out")
@Tag("claims")
@Tag("sold-out")
@DisplayName("Claims: a sold-out ticket type is refused and never oversold")
class ClaimSoldOutTest {

  private static final int ONE_SEAT = 1;
  private static final int THREE_SEATS = 3;
  private static final int RACING_BUYERS = 10;
  private static final int CREATED = 201;
  private static final int CONFLICT = 409;

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("negative")
  @Severity(SeverityLevel.BLOCKER)
  @DisplayName("TC-CLM-006 Claiming a sold-out ticket type: 409 SOLD_OUT, still only one ticket")
  void soldOutTicketTypeRefusesTheNextBuyer() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(ONE_SEAT);
    long onlyTicket = ClaimCalls.issued(ticketType);

    ClaimCalls.claim(ticketType, ClaimAttempt.fresh())
        .then().spec(ApiErrors.apiError(CONFLICT, ApiErrors.SOLD_OUT))
        .body("message", equalTo("Ticket type " + ticketType.ticketTypeId()
            + " is sold out (capacity " + ONE_SEAT + ")"));

    // The decisive check: the refused buyer left nothing behind.
    ClaimCalls.list(ticketType).then()
        .body("$", hasSize(1))
        .body("id", contains((int) onlyTicket));
  }

  @Test
  @Tag("edge")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("TC-CLM-007 Ten buyers racing for three seats: exactly 3 issued, 7 sold out")
  void racingBuyersNeverOversell() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(THREE_SEATS);
    List<Callable<Response>> buyers = new ArrayList<>();
    for (int i = 0; i < RACING_BUYERS; i++) {
      ClaimAttempt buyer = ClaimAttempt.fresh();
      buyers.add(() -> ClaimCalls.claim(ticketType, buyer));
    }

    List<Response> answers = Parallel.sendAll(buyers);

    assertAll(
        () -> assertEquals(THREE_SEATS, countWithStatus(answers, CREATED)),
        () -> assertEquals(RACING_BUYERS - THREE_SEATS, countSoldOut(answers)));
    ClaimCalls.list(ticketType).then().body("$", hasSize(THREE_SEATS));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-CLM-018 Cancelling a ticket on a sold-out type frees the seat for a new buyer")
  void cancellationFreesTheSeat() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(ONE_SEAT);
    long cancelledTicket = ClaimCalls.issued(ticketType);
    ClaimCalls.cancel(ticketType, cancelledTicket).then().statusCode(200);

    ClaimCalls.claim(ticketType, ClaimAttempt.fresh())
        .then().statusCode(CREATED)
        .body("status", equalTo("ISSUED"));

    ClaimCalls.list(ticketType).then()
        .body("status", contains("CANCELLED", "ISSUED"));
  }

  private static long countWithStatus(List<Response> answers, int status) {
    return answers.stream().filter(answer -> answer.statusCode() == status).count();
  }

  private static long countSoldOut(List<Response> answers) {
    return answers.stream()
        .filter(answer -> answer.statusCode() == CONFLICT)
        .filter(answer -> ApiErrors.SOLD_OUT.equals(answer.jsonPath().getString("code")))
        .count();
  }
}
