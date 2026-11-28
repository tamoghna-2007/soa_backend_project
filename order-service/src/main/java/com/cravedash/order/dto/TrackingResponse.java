package com.cravedash.order.dto;

import com.cravedash.order.model.OrderStatus;

import java.util.List;

public record TrackingResponse(
        Long orderId,
        OrderStatus currentStatus,
        List<OrderStatusHistoryResponse> history
) {
}
