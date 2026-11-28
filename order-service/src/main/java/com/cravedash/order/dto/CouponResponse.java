package com.cravedash.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CouponResponse(
        Long id,
        String code,
        BigDecimal discountPercentage,
        BigDecimal minimumOrderAmount,
        BigDecimal maximumDiscount,
        LocalDateTime expiryDate,
        Integer usageLimit,
        Integer usedCount,
        boolean active,
        LocalDateTime createdAt
) {
}
