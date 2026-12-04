package dev.gopichand.orderflow.inventory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gopichand.orderflow.inventory.api.ProductController;
import dev.gopichand.orderflow.inventory.config.SecurityConfig;
import dev.gopichand.orderflow.inventory.domain.DuplicateSkuException;
import dev.gopichand.orderflow.inventory.domain.Product;
import dev.gopichand.orderflow.inventory.domain.ProductService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
@Import(SecurityConfig.class)
class ProductControllerTest {

    private static final String NEW_PRODUCT =
            "{\"sku\":\"ss-006\",\"name\":\"Laptop Stand\",\"price\":45.00,\"availableQuantity\":10}";

    @Autowired MockMvc mvc;
    @MockitoBean ProductService productService;

    @Test
    void anyoneCanBrowseTheCatalog() throws Exception {
        when(productService.findAll()).thenReturn(List.of(new Product("KB-001", "Mechanical Keyboard", new BigDecimal("89.99"), 50)));

        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value("KB-001"))
                .andExpect(jsonPath("$[0].availableQuantity").value(50));
    }

    @Test
    void customersCannotAddProducts() throws Exception {
        mvc.perform(post("/api/products").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PRODUCT))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminsCanAddProducts() throws Exception {
        when(productService.create(any())).thenReturn(new Product("SS-006", "Laptop Stand", new BigDecimal("45.00"), 10));

        mvc.perform(post("/api/products").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PRODUCT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("SS-006"));
    }

    @Test
    void duplicateSkuIsAConflict() throws Exception {
        when(productService.create(any())).thenThrow(new DuplicateSkuException("SS-006"));

        mvc.perform(post("/api/products").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PRODUCT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A product with SKU SS-006 already exists"));
    }

    @Test
    void invalidProductIsABadRequest() throws Exception {
        mvc.perform(post("/api/products").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"name\":\"x\",\"price\":-1,\"availableQuantity\":-5}"))
                .andExpect(status().isBadRequest());
    }
}
