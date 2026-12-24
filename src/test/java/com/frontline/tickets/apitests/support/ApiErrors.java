package com.frontline.tickets.apitests.support;

import static org.hamcrest.Matchers.equalTo;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.ResponseSpecification;

/** Expectations for the contract's single error shape, {@code ApiError}. */
public final class ApiErrors {

  public static final String NOT_FOUND = "NOT_FOUND";
  public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
  public static final String SOLD_OUT = "SOLD_OUT";
  public static final String IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED";

  private ApiErrors() {
  }

  /** The status, JSON media type and full {@code ApiError} shape, whatever the error code. */
  public static ResponseSpecification apiError(int status) {
    return new ResponseSpecBuilder()
        .expectStatusCode(status)
        .expectContentType(ContentType.JSON)
        .expectBody(Schemas.matches("api-error.json"))
        .expectBody("status", equalTo(status))
        .build();
  }

  /** As {@link #apiError(int)}, and the machine-readable {@code code} clients branch on. */
  public static ResponseSpecification apiError(int status, String code) {
    return new ResponseSpecBuilder()
        .addResponseSpecification(apiError(status))
        .expectBody("code", equalTo(code))
        .build();
  }
}
