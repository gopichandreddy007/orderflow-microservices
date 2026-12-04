package dev.gopichand.orderflow.order.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "orderflow")
public record OrderFlowProperties(Topics topics, Jwt jwt, DemoUsers demoUsers) {

    public record Topics(String ordersCreated, String inventoryResults) {}

    public record Jwt(String secret, Duration ttl) {}

    public record DemoUsers(String customerPassword, String adminPassword) {}
}
