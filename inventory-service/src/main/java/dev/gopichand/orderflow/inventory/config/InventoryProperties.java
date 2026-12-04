package dev.gopichand.orderflow.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "orderflow")
public record InventoryProperties(Topics topics, Jwt jwt) {

    public record Topics(String ordersCreated, String inventoryResults) {}

    public record Jwt(String secret) {}
}
