package com.frontline.tickets.apitests;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ClaimAttempt;
import com.frontline.tickets.apitests.support.ClaimCalls;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.Parallel;
import com.frontline.tickets.apitests.support.Schemas;
import com.frontline.tickets.apitests.support.TestData;
import com.frontline.tickets.apitests.support.TicketTypeRef;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.response.Response;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** The founder's refund incident: a retried claim must never issue a second ticket. */
@Epic("Frontline Tickets API")
@Feature("Claims: retry safety")
@Tag("claims")
@Tag("retry-safety")
@DisplayName("Claims: a retried request never issues a second ticket")
class ClaimRetrySafetyTest {

  private static final int CAPACITY = 5;
  private static final int BURST = 10;
  private static final int CREATED = 201;
  private static final int CONFLICT = 409;

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("edge")
  @Severity(SeverityLevel.BLOCKER)
  @DisplayName("TC-CLM-003 Retrying the same claim returns the same ticket and stores only one")
  void retriedClaimNeverIssuesASecondTicket() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt attempt = ClaimAttempt.fresh();

    Response original = ClaimCalls.claim(ticketType, attempt);
    Response retry = ClaimCalls.claim(ticketType, attempt);

    original.then().statusCode(CREATED).header(ClaimCalls.IDEMPOTENT_REPLAYED, nullValue());
    retry.then().statusCode(CREATED).header(ClaimCalls.IDEMPOTENT_REPLAYED, equalTo("true"))
        .body(Schemas.matches("claim.json"));
    assertAll(
        () -> assertEquals(original.jsonPath().getLong("id"), retry.jsonPath().getLong("id")),
        () -> assertEquals(original.header("Location"), retry.header("Location")),
        () -> assertEquals(original.jsonPath().getMap(""), retry.jsonPath().getMap("")));
    // The decisive check: what was stored, not what was answered.
    // DEMO (demo/red-build only): deliberately wrong, expects 2 stored claims, to show a red build.
    ClaimCalls.list(ticketType).then().statusCode(200)
        .body("$", hasSize(2))
        .body("id", contains(original.jsonPath().getInt("id")));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-CLM-004 Reusing a key for a different buyer: 422, and nothing new is stored")
  void reusedKeyWithADifferentBuyerIsRefused() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt original = ClaimAttempt.fresh();
    ClaimCalls.claim(ticketType, original).then().statusCode(CREATED);
    ClaimAttempt sameKeyOtherBuyer =
        new ClaimAttempt(original.idempotencyKey(), TestData.uniqueEmail());

    ClaimCalls.claim(ticketType, sameKeyOtherBuyer)
        .then().spec(ApiErrors.apiError(422, ApiErrors.IDEMPOTENCY_KEY_REUSED));

    ClaimCalls.list(ticketType).then()
        .body("$", hasSize(1))
        .body("buyerEmail", contains(original.buyerEmail()));
  }

  @Test
  @Tag("edge")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("TC-CLM-005 Ten identical claims at the same moment store exactly one ticket")
  void burstOfIdenticalClaimsStoresOneTicket() {
    TicketTypeRef ticketType = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    ClaimAttempt attempt = ClaimAttempt.fresh();

    List<Response> answers = Parallel.repeat(BURST, () -> ClaimCalls.claim(ticketType, attempt));

    Set<Long> issuedIds = answers.stream()
        .filter(answer -> answer.statusCode() == CREATED)
        .map(answer -> answer.jsonPath().getLong("id"))
        .collect(Collectors.toSet());
    assertAll(
        () -> assertEquals(1, issuedIds.size(), "every successful answer names one same ticket"),
        () -> assertTrue(answers.stream().allMatch(ClaimRetrySafetyTest::isIssuedOrInFlight),
            "a racing retry may only be told the first is still in flight"));
    ClaimCalls.list(ticketType).then().body("$", hasSize(1));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-CLM-019 The same key on two ticket types makes two different claims")
  void sameKeyOnTwoTicketTypesMakesTwoClaims() {
    TicketTypeRef standard = fixtures.createTicketTypeOnNewEvent(CAPACITY);
    TicketTypeRef vip = new TicketTypeRef(standard.eventId(),
        fixtures.createTicketType(standard.eventId(), CAPACITY));
    ClaimAttempt attempt = ClaimAttempt.fresh();

    Response onStandard = ClaimCalls.claim(standard, attempt);
    Response onVip = ClaimCalls.claim(vip, attempt);

    onStandard.then().statusCode(CREATED);
    onVip.then().statusCode(CREATED).header(ClaimCalls.IDEMPOTENT_REPLAYED, nullValue())
        .body("ticketTypeId", equalTo((int) vip.ticketTypeId()));
    assertNotEquals(onStandard.jsonPath().getLong("id"), onVip.jsonPath().getLong("id"));
  }

  private static boolean isIssuedOrInFlight(Response answer) {
    return answer.statusCode() == CREATED
        || answer.statusCode() == CONFLICT
        && "IDEMPOTENCY_KEY_IN_FLIGHT".equals(answer.jsonPath().getString("code"));
  }
}
