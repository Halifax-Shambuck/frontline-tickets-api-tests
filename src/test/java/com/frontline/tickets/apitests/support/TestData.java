package com.frontline.tickets.apitests.support;

import com.frontline.tickets.apitests.model.EventRequest;
import com.frontline.tickets.apitests.model.TicketTypeRequest;
import java.math.BigDecimal;
import java.util.UUID;

/** Fresh, unique values for each test, so no two tests ever share data. */
public final class TestData {

  // An id the in-memory sequence will not reach during a run.
  public static final long UNKNOWN_ID = 999_999_999L;
  // The API stores a local date-time (see DEF-1), so tests send one without an offset.
  public static final String FUTURE_START = "2027-06-01T19:00:00";
  public static final BigDecimal STANDARD_PRICE = new BigDecimal("25.00");

  private TestData() {
  }

  public static String uniqueEmail() {
    return "buyer-" + UUID.randomUUID() + "@example.com";
  }

  // Clients send a fresh UUID per purchase intent; the API accepts 16-128 of [A-Za-z0-9-].
  public static String newIdempotencyKey() {
    return UUID.randomUUID().toString();
  }

  public static EventRequest anEvent() {
    return new EventRequest("Event " + shortId(), "Accra Arena", FUTURE_START);
  }

  public static TicketTypeRequest aTicketType(int capacity) {
    return new TicketTypeRequest("Standard " + shortId(), STANDARD_PRICE, capacity);
  }

  private static String shortId() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
