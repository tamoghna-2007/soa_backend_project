package com.cravedash.order.dto;

import com.cravedash.order.model.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(Long orderId, Long userId, Long restaurantId, BigDecimal totalAmount, OrderStatus orderStatus,
                           LocalDateTime createdAt, List<OrderItemResponse> items, String couponCode,
                           BigDecimal originalAmount, BigDecimal discountAmount, BigDecimal finalAmount) {
}
