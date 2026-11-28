package com.cravedash.order.dto;

import com.cravedash.order.model.OrderStatus;

import java.time.LocalDateTime;

public record OrderStatusHistoryResponse(
        Long id,
        Long orderId,
        OrderStatus status,
        String description,
        LocalDateTime updatedAt
) {
}
