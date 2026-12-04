package dev.gopichand.orderflow.inventory.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Positive to restock, negative to write stock off. */
public record StockAdjustmentRequest(@Min(-100000) @Max(100000) int delta) {}
