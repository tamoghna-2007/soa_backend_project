package com.cravedash.order.dto;

import java.math.BigDecimal;

public record OrderItemResponse(Long orderItemId, Long menuItemId, Integer quantity, BigDecimal unitPrice) {
}
