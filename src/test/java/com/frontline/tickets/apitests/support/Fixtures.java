package com.frontline.tickets.apitests.support;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;

import com.frontline.tickets.apitests.model.EventRequest;
import com.frontline.tickets.apitests.model.TicketTypeRequest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Creates a test's own events and ticket types through the API and deletes its events after the
 * test, so every test is independent of the seed data and of every other test.
 *
 * <p>Register per test class with {@code @RegisterExtension final Fixtures fixtures = new
 * Fixtures();}.
 */
public final class Fixtures implements AfterEachCallback {

  private static final int CREATED = 201;
  private static final int NO_CONTENT = 204;
  private static final int NOT_FOUND = 404;

  private final List<Long> createdEventIds = new ArrayList<>();

  public long createEvent() {
    return createEvent(TestData.anEvent());
  }

  public long createEvent(EventRequest event) {
    long eventId = given().spec(ApiSpecs.json())
        .body(event)
        .post(Endpoints.EVENTS)
        .then().statusCode(CREATED)
        .extract().jsonPath().getLong("id");
    cleanUpEvent(eventId);
    return eventId;
  }

  /** For an event a test created itself through the endpoint under test. */
  public void cleanUpEvent(long eventId) {
    createdEventIds.add(eventId);
  }

  /** A new event with one ticket type of the given capacity: the usual start for claim tests. */
  public TicketTypeRef createTicketTypeOnNewEvent(int capacity) {
    long eventId = createEvent();
    return new TicketTypeRef(eventId, createTicketType(eventId, capacity));
  }

  public long createTicketType(long eventId, int capacity) {
    return createTicketType(eventId, TestData.aTicketType(capacity));
  }

  public long createTicketType(long eventId, TicketTypeRequest ticketType) {
    return given().spec(ApiSpecs.json())
        .body(ticketType)
        .post(Endpoints.TICKET_TYPES, eventId)
        .then().statusCode(CREATED)
        .extract().jsonPath().getLong("id");
  }

  // Deleting the event removes its ticket types too. 404 is accepted here only because a test
  // may already have deleted its own event on purpose (TC-EVT-010); this is cleanup, not a check.
  @Override
  public void afterEach(ExtensionContext context) {
    for (long eventId : createdEventIds) {
      given().spec(ApiSpecs.json())
          .delete(Endpoints.EVENT, eventId)
          .then().statusCode(anyOf(is(NO_CONTENT), is(NOT_FOUND)));
    }
    createdEventIds.clear();
  }
}
