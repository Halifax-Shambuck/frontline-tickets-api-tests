package com.frontline.tickets.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.apitests.model.EventRequest;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

@Epic("Frontline Tickets API")
@Feature("Events")
@Tag("events")
@DisplayName("Events: create, read, update and delete against the contract")
class EventsTest {

  @RegisterExtension
  final Fixtures fixtures = new Fixtures();

  @Test
  @Tag("positive")
  @DisplayName("TC-EVT-001 POST creates an event: 201, Location to it, body as sent")
  void createReturnsTheEventAndItsLocation() {
    EventRequest event = TestData.anEvent();

    Response created = given().spec(ApiSpecs.json()).body(event)
        .when().post(Endpoints.EVENTS);

    created.then().statusCode(201).contentType(ContentType.JSON)
        .body(Schemas.matches("event.json"))
        .body("name", equalTo(event.name()))
        .body("venue", equalTo(event.venue()))
        .body("startsAt", equalTo(event.startsAt()));
    long eventId = created.jsonPath().getLong("id");
    fixtures.cleanUpEvent(eventId);
    assertEquals(ApiSpecs.BASE_URI + Endpoints.EVENTS + "/" + eventId, created.header("Location"));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-EVT-002 POST with no fields: 400 naming name, venue and startsAt")
  void createWithNoFieldsNamesEveryMissingField() {
    given().spec(ApiSpecs.json()).body("{}")
        .when().post(Endpoints.EVENTS)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey("name"))
        .body("fields", hasKey("venue"))
        .body("fields", hasKey("startsAt"));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-EVT-003 POST with a one-space name: 400 naming only the name")
  void createWithABlankNameNamesOnlyTheName() {
    EventRequest blankName = new EventRequest(" ", "Accra Arena", TestData.FUTURE_START);

    given().spec(ApiSpecs.json()).body(blankName)
        .when().post(Endpoints.EVENTS)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", aMapWithSize(1))
        .body("fields", hasKey("name"));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-EVT-004 GET lists events: 200, every item matches the contract, own event in it")
  void listIncludesTheTestsOwnEvent() {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENTS)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("event-list.json"))
        .body("id", hasItem((int) eventId));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-EVT-005 GET by id: 200 with exactly the stored values")
  void readReturnsTheStoredEvent() {
    EventRequest event = TestData.anEvent();
    long eventId = fixtures.createEvent(event);

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, eventId)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("event.json"))
        .body("id", equalTo((int) eventId))
        .body("name", equalTo(event.name()))
        .body("venue", equalTo(event.venue()))
        .body("startsAt", equalTo(event.startsAt()));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-EVT-006 GET an unknown event: 404 NOT_FOUND naming the id")
  void readOfAnUnknownEventIsNotFound() {
    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND))
        .body("message", equalTo("Event " + TestData.UNKNOWN_ID + " not found"));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-EVT-007 PUT updates an event: 200 with new values, and a later GET agrees")
  void updateChangesTheStoredEvent() {
    long eventId = fixtures.createEvent();
    EventRequest changed = new EventRequest("Renamed night", "Kumasi Hall", "2027-07-02T18:30:00");

    given().spec(ApiSpecs.json()).body(changed)
        .when().put(Endpoints.EVENT, eventId)
        .then().statusCode(200).contentType(ContentType.JSON)
        .body(Schemas.matches("event.json"))
        .body("name", equalTo(changed.name()));

    Response stored = given().spec(ApiSpecs.json()).get(Endpoints.EVENT, eventId);
    assertAll(
        () -> assertEquals(changed.name(), stored.jsonPath().getString("name")),
        () -> assertEquals(changed.venue(), stored.jsonPath().getString("venue")),
        () -> assertEquals(changed.startsAt(), stored.jsonPath().getString("startsAt")));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-EVT-008 PUT with an empty name: 400, and the stored event is unchanged")
  void invalidUpdateLeavesTheEventUnchanged() {
    EventRequest original = TestData.anEvent();
    long eventId = fixtures.createEvent(original);
    EventRequest emptyName = new EventRequest("", "Elsewhere", TestData.FUTURE_START);

    given().spec(ApiSpecs.json()).body(emptyName)
        .when().put(Endpoints.EVENT, eventId)
        .then().spec(ApiErrors.apiError(400, ApiErrors.VALIDATION_FAILED))
        .body("fields", hasKey("name"));

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, eventId)
        .then().body("name", equalTo(original.name()))
        .body("venue", equalTo(original.venue()));
  }

  @Test
  @Tag("negative")
  @DisplayName("TC-EVT-009 PUT an unknown event: 404 NOT_FOUND")
  void updateOfAnUnknownEventIsNotFound() {
    given().spec(ApiSpecs.json()).body(TestData.anEvent())
        .when().put(Endpoints.EVENT, TestData.UNKNOWN_ID)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }

  @Test
  @Tag("positive")
  @DisplayName("TC-EVT-010 DELETE an event: 204 with no body, then GET is 404")
  void deleteRemovesTheEvent() {
    long eventId = fixtures.createEvent();

    given().spec(ApiSpecs.json())
        .when().delete(Endpoints.EVENT, eventId)
        .then().statusCode(204).body(emptyString());

    given().spec(ApiSpecs.json())
        .when().get(Endpoints.EVENT, eventId)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }

  @Test
  @Tag("edge")
  @DisplayName("TC-EVT-011 DELETE the same event twice: the second is 404 NOT_FOUND")
  void secondDeleteOfTheSameEventIsNotFound() {
    long eventId = fixtures.createEvent();
    given().spec(ApiSpecs.json()).delete(Endpoints.EVENT, eventId).then().statusCode(204);

    given().spec(ApiSpecs.json())
        .when().delete(Endpoints.EVENT, eventId)
        .then().spec(ApiErrors.apiError(404, ApiErrors.NOT_FOUND));
  }
}
