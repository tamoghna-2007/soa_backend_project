package com.cravedash.order.dto;

import com.cravedash.order.model.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record OrderStatusUpdateRequest(@NotNull(message = "Order status is required") OrderStatus orderStatus) {
}
