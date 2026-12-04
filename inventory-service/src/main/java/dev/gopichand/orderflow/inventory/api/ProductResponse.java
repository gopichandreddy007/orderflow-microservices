package dev.gopichand.orderflow.inventory.api;

import dev.gopichand.orderflow.inventory.domain.Product;
import java.math.BigDecimal;

public record ProductResponse(String sku, String name, BigDecimal price, int availableQuantity) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getSku(), p.getName(), p.getPrice(), p.getAvailableQuantity());
    }
}
