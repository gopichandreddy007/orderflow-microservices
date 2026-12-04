package dev.gopichand.orderflow.order.domain;

public enum OrderStatus {
    /** Saved and waiting for the inventory service to reserve stock. */
    PENDING,
    /** Stock was reserved; the order total is known. */
    CONFIRMED,
    /** Inventory could not reserve every line, so nothing was reserved. */
    REJECTED
}
