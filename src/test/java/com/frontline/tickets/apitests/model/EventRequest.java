package com.frontline.tickets.apitests.model;

/** Body of POST and PUT /api/events. {@code startsAt} is a string so tests send exact text. */
public record EventRequest(String name, String venue, String startsAt) {
}
