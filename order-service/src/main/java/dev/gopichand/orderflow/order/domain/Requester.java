package dev.gopichand.orderflow.order.domain;

/** The authenticated caller: customers see only their own orders, admins see all. */
public record Requester(String username, boolean admin) {}
