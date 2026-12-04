package dev.gopichand.orderflow.inventory.domain;

import dev.gopichand.orderflow.inventory.api.CreateProductRequest;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<Product> findAll() {
        return products.findAll(Sort.by("sku"));
    }

    @Transactional(readOnly = true)
    public Product findBySku(String sku) {
        return products.findBySku(normalise(sku)).orElseThrow(() -> new ProductNotFoundException(sku));
    }

    @Transactional
    public Product create(CreateProductRequest request) {
        String sku = normalise(request.sku());
        if (products.existsBySku(sku)) {
            throw new DuplicateSkuException(sku);
        }
        return products.save(new Product(sku, request.name().trim(), request.price(), request.availableQuantity()));
    }

    @Transactional
    public Product adjustStock(String sku, int delta) {
        Product product = findBySku(sku);
        product.adjustStock(delta);
        return product;
    }

    private static String normalise(String sku) {
        return sku.trim().toUpperCase();
    }
}
