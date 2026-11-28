package com.cravedash.order.event;

import com.cravedash.order.model.OrderStatus;

public record OrderStatusChangedEvent(
        Long orderId,
        Long userId,
        OrderStatus status,
        String authorization
) {
}
