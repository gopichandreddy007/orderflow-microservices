package dev.gopichand.orderflow.order.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateOrderRequest(@NotEmpty @Size(max = 50) List<@Valid Line> lines) {

    public record Line(@NotBlank @Size(max = 64) String sku, @Min(1) @Max(1000) int quantity) {}
}
