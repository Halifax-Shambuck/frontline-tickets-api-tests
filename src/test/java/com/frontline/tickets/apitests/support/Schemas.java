package com.frontline.tickets.apitests.support;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchema;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import org.hamcrest.Matcher;

/**
 * Matchers for the JSON schemas in {@code src/test/resources/schemas/}, written from the API's
 * OpenAPI contract.
 *
 * <p>Schemas are loaded by URI, not as text, so a list schema can {@code $ref} its item schema
 * ("event.json") and each shape is written once.
 */
public final class Schemas {

  private static final String FOLDER = "/schemas/";

  private Schemas() {
  }

  public static Matcher<?> matches(String schemaFile) {
    return matchesJsonSchema(locate(schemaFile));
  }

  private static URI locate(String schemaFile) {
    URL resource = Schemas.class.getResource(FOLDER + schemaFile);
    if (resource == null) {
      throw new IllegalArgumentException("No schema " + FOLDER + schemaFile + " on the classpath");
    }
    try {
      return resource.toURI();
    } catch (URISyntaxException cause) {
      throw new IllegalStateException("Schema " + schemaFile + " has an invalid location", cause);
    }
  }
}
