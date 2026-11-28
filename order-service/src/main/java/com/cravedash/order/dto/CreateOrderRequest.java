package com.cravedash.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateOrderRequest(
        @NotNull(message = "User ID is required")
        Long userId,

        @NotNull(message = "Restaurant ID is required")
        Long restaurantId,

        @Valid
        @NotNull(message = "Items are required")
        List<OrderItemRequest> items,

        String couponCode
) {
    public CreateOrderRequest(Long userId, Long restaurantId, List<OrderItemRequest> items) {
        this(userId, restaurantId, items, null);
    }
}
