package dev.gopichand.orderflow.order.api;

import dev.gopichand.orderflow.order.domain.OrderService;
import dev.gopichand.orderflow.order.domain.Requester;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Place an order; it starts PENDING until inventory reserves stock")
    public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody CreateOrderRequest request, Authentication auth) {
        OrderResponse order = orderService.placeOrder(auth.getName(), request);
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one order (customers can only see their own)")
    public OrderResponse getOrder(@PathVariable UUID id, Authentication auth) {
        return orderService.getOrder(id, requester(auth));
    }

    @GetMapping
    @Operation(summary = "List orders, newest first (admins see every customer's orders)")
    public PageResponse<OrderResponse> listOrders(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Authentication auth) {
        return orderService.listOrders(requester(auth), pageable);
    }

    private static Requester requester(Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return new Requester(auth.getName(), admin);
    }
}
