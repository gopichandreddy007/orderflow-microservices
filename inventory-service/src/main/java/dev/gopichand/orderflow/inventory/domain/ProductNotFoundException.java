package dev.gopichand.orderflow.inventory.domain;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(String sku) {
        super("Product " + sku + " was not found");
    }
}
