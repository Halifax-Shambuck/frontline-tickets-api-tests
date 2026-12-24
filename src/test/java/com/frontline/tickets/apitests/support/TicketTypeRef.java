package com.frontline.tickets.apitests.support;

/** The two ids that locate a ticket type, and so its claims. */
public record TicketTypeRef(long eventId, long ticketTypeId) {

  /** Absolute URI the API should return in {@code Location} for one of this type's claims. */
  public String claimLocation(long claimId) {
    return ApiSpecs.BASE_URI + Endpoints.EVENTS + "/" + eventId + "/ticket-types/" + ticketTypeId
        + "/claims/" + claimId;
  }
}
