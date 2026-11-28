package com.cravedash.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CouponValidationRequest(
        @NotBlank(message = "Coupon code is required")
        @Size(max = 32, message = "Coupon code must be at most 32 characters")
        String couponCode,

        @NotNull(message = "Order subtotal is required")
        @DecimalMin(value = "0.00", message = "Order subtotal cannot be negative")
        @Digits(integer = 12, fraction = 2, message = "Order subtotal supports at most 2 decimal places")
        BigDecimal orderSubtotal
) {
}
