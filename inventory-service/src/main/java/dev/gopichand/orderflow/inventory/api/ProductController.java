package dev.gopichand.orderflow.inventory.api;

import dev.gopichand.orderflow.inventory.domain.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "List the catalog with current stock")
    public List<ProductResponse> list() {
        return productService.findAll().stream().map(ProductResponse::from).toList();
    }

    @GetMapping("/{sku}")
    @Operation(summary = "Get one product by SKU")
    public ProductResponse get(@PathVariable String sku) {
        return ProductResponse.from(productService.findBySku(sku));
    }

    @PostMapping
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Add a product (ADMIN)")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        ProductResponse product = ProductResponse.from(productService.create(request));
        return ResponseEntity.created(URI.create("/api/products/" + product.sku())).body(product);
    }

    @PatchMapping("/{sku}/stock")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Restock or write off stock (ADMIN)")
    public ProductResponse adjustStock(@PathVariable String sku, @Valid @RequestBody StockAdjustmentRequest request) {
        return ProductResponse.from(productService.adjustStock(sku, request.delta()));
    }
}
