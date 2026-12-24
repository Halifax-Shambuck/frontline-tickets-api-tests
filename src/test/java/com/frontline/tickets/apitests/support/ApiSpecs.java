package com.frontline.tickets.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.JsonConfig;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.path.json.config.JsonPathConfig.NumberReturnType;
import io.restassured.specification.RequestSpecification;

/**
 * The one request specification every test starts from: base URI, JSON headers, Allure capture
 * and failure-only logging.
 */
public final class ApiSpecs {

  public static final String BASE_URI =
      System.getProperty("api.baseUri", "http://localhost:8080");

  // Short connect timeout so a wrong or stopped target fails the run in seconds, not minutes.
  private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
  private static final int READ_TIMEOUT_MILLIS = 30_000;

  private ApiSpecs() {
  }

  public static RequestSpecification json() {
    return new RequestSpecBuilder()
        .setBaseUri(BASE_URI)
        .setContentType(ContentType.JSON)
        .setAccept(ContentType.JSON)
        // Builders do not copy static RestAssured settings, so the config is passed explicitly.
        .setConfig(config())
        .addFilter(new AllureRestAssured())
        .build();
  }

  private static RestAssuredConfig config() {
    return RestAssuredConfig.config()
        .logConfig(LogConfig.logConfig().enableLoggingOfRequestAndResponseIfValidationFails())
        // Prices such as 0.01 would be read as float by default and compare inexactly.
        .jsonConfig(JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL))
        .httpClient(HttpClientConfig.httpClientConfig()
            .setParam("http.connection.timeout", CONNECT_TIMEOUT_MILLIS)
            .setParam("http.socket.timeout", READ_TIMEOUT_MILLIS));
  }
}
