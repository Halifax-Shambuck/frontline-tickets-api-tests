package com.frontline.tickets.apitests.model;

import java.math.BigDecimal;

/** Body of POST and PUT .../ticket-types. BigDecimal keeps prices such as 0.01 exact. */
public record TicketTypeRequest(String name, BigDecimal price, Integer capacity) {
}
