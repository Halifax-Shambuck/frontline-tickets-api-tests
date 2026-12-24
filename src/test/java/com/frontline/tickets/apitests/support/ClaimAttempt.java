package com.frontline.tickets.apitests.support;

/**
 * One purchase intent: the Idempotency-Key and the buyer. Sending the same attempt twice is a
 * client retry; a new attempt is a new purchase.
 */
public record ClaimAttempt(String idempotencyKey, String buyerEmail) {

  public static ClaimAttempt fresh() {
    return new ClaimAttempt(TestData.newIdempotencyKey(), TestData.uniqueEmail());
  }

  public static ClaimAttempt forBuyer(String buyerEmail) {
    return new ClaimAttempt(TestData.newIdempotencyKey(), buyerEmail);
  }
}
