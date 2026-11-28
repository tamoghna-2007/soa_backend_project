package com.cravedash.order.dto;

import java.math.BigDecimal;

public record CouponValidationResponse(
        String couponCode,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal finalAmount
) {
}
