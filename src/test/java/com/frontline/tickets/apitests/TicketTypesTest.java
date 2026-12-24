package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.apitests.model.TicketTypeRequest;
import com.frontline.tickets.apitests.support.ApiErrors;
import com.frontline.tickets.apitests.support.ApiSpecs;
import com.frontline.tickets.apitests.support.Endpoints;
import com.frontline.tickets.apitests.support.Fixtures;
import com.frontline.tickets.apitests.support.Schemas;
import com.frontline.tickets.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

@Epic("Frontline Tickets API")
@Feature("Ticket types")
@Tag("ticket-types")
@DisplayName("Ticket types: create, read, update and delete, with boundary values")
class TicketTypesTest {

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("positive")
  @DisplayName("TC-TT-001 POST creates a ticket type: 201, Location to it, body as sent")
  void createReturnsTheTicketTypeAndItsLocation() {
    long eventId = fixtures.createEvent();
    TicketTypeRequest ticketType = new TicketTypeRequest("VIP", new BigDecimal("25.00"), 10);

    Response created = given().spec(ApiSpecs.json()).body(ticketType)
        .when().post(Endpoints.TICKET_TYPES, eventId);

    created.then().statusCode(201).contentType(ContentType.JSON)
        .body(Schemas.matches("ticket-type.json"))
        .body("eventId", equalTo((int) eventId))
        .body("name", equalTo("VIP"))
        .body("price", comparesEqualTo(new BigDecimal("25.00")))
        .body("capacity", equalTo(10));
    String expectedLocation = ApiSpecs.BASE_URI + Endpoints.EVENTS + "/" + eventId
        + "/ticket-types/" + created.jsonPath().getLong("id");
    assertEquals(expectedLocation, created.header("Location"));
  }

  @ParameterizedTest(name = "{0}: price {1}, capacity {2}")
  @CsvFileSource(resources = "/data/ticket-types-accepted.csv", numLinesToSkip = 1)
  @Tag("edge")
  @DisplayName("TC-TT-002 POST at the lowest allowed values is accepted and stored as sent")
  void lowestAllowedValuesAreAccepted(String scenario, BigDecimal price, int capacity) {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json()).body(new TicketTypeRequest("Edge " + scenario, price, capacity))
        .when().post(Endpoints.TICKET_TYPES, eventId)
        .then().statusCode(201)
        .body(Schemas.matches("ticket-type.json"))
        .body("price", comparesEqualTo(price))
        .body("capacity", equalTo(capacity));
  }

  @ParameterizedTest(name = "{0}: {4} is reported")
  @CsvFileSource(resources = "/data/ticket-types-rejected.csv", numLinesToSkip = 1)
  @Tag("negative")
  @DisplayName("TC-TT-003 POST just outside a limit: 400 naming the field")
  void valuesOutsideTheLimitsAreRefused(
      String scenario, String name, BigDecimal price, int capacity, String invalidField) {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json()).body(new TicketTypeRequest(name, price, capacity))
        .when().post(Endpoints.TICKET_TYPES, eventId)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey(invalidField));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-TT-004 POST under an unknown event: 404 NOT_FOUND")
  void createUnderAnUnknownEventIsNotFound() {
    given().spec(ApiSpecs.json()).body(TestData.aTicketType(5))
        .when().post(Endpoints.TICKET_TYPES, TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo("Event " + TestData.UNKNOWN_ID + " not found"));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-TT-005 GET lists exactly the event's own ticket types")
  void listReturnsOnlyThisEventsTicketTypes() {
    long eventId = fixtures.createEvent();
    long standard = fixtures.createTicketType(eventId, 100);
    long vip = fixtures.createTicketType(eventId, 10);

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPES, eventId)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("ticket-type-list.json"))
        .body("id", containsInAnyOrder((int) standard, (int) vip));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-TT-006 GET by id: 200 with exactly the stored values")
  void readReturnsTheStoredTicketType() {
    long eventId = fixtures.createEvent();
    TicketTypeRequest ticketType = TestData.aTicketType(7);
    long ticketTypeId = fixtures.createTicketType(eventId, ticketType);

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("ticket-type.json"))
        .body("name", equalTo(ticketType.name()))
        .body("price", comparesEqualTo(ticketType.price()))
        .body("capacity", equalTo(7));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-TT-007 GET a ticket type under the wrong event: 404 naming both ids")
  void readUnderTheWrongEventIsNotFound() {
    long ownerEventId = fixtures.createEvent();
    long otherEventId = fixtures.createEvent();
    long ticketTypeId = fixtures.createTicketType(ownerEventId, 5);

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPE, otherEventId, ticketTypeId)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message",
            equalTo("Ticket type " + ticketTypeId + " not found for event " + otherEventId));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-TT-008 PUT updates a ticket type: 200, and a later GET agrees")
  void updateChangesTheStoredTicketType() {
    long eventId = fixtures.createEvent();
    long ticketTypeId = fixtures.createTicketType(eventId, 5);
    TicketTypeRequest changed = new TicketTypeRequest("VIP", new BigDecimal("80.00"), 3);

    given().spec(ApiSpecs.json()).body(changed)
        .when().put(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().statusCode(200).body(Schemas.matches("ticket-type.json"));

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().body("name", equalTo("VIP"))
        .body("price", comparesEqualTo(new BigDecimal("80.00")))
        .body("capacity", equalTo(3));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-TT-009 PUT with capacity 0: 400, and the stored capacity is unchanged")
  void invalidUpdateLeavesTheTicketTypeUnchanged() {
    long eventId = fixtures.createEvent();
    long ticketTypeId = fixtures.createTicketType(eventId, 5);
    TicketTypeRequest zeroSeats = new TicketTypeRequest("Zero", BigDecimal.ONE, 0);

    given().spec(ApiSpecs.json()).body(zeroSeats)
        .when().put(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey("capacity"));

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().body("capacity", equalTo(5));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-TT-010 DELETE a ticket type: 204 with no body, then GET is 404")
  void deleteRemovesTheTicketType() {
    long eventId = fixtures.createEvent();
    long ticketTypeId = fixtures.createTicketType(eventId, 5);

    given().spec(ApiSpecs.json())
        .when().delete(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().statusCode(204).body(emptyString());

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.TICKET_TYPE, eventId, ticketTypeId)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-TT-011 DELETE an unknown ticket type: 404 NOT_FOUND")
  void deleteOfAnUnknownTicketTypeIsNotFound() {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json())
        .when().delete(Endpoints.TICKET_TYPE, eventId, TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }
}
