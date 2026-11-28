package com.cravedash.order.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CouponRequest(
        @NotBlank(message = "Coupon code is required")
        @Size(max = 32, message = "Coupon code must be at most 32 characters")
        String code,

        @NotNull(message = "Discount percentage is required")
        @DecimalMin(value = "1.00", message = "Discount percentage must be at least 1")
        @DecimalMax(value = "100.00", message = "Discount percentage cannot exceed 100")
        @Digits(integer = 3, fraction = 2, message = "Discount percentage supports at most 2 decimal places")
        BigDecimal discountPercentage,

        @NotNull(message = "Minimum order amount is required")
        @DecimalMin(value = "0.00", message = "Minimum order amount cannot be negative")
        @Digits(integer = 12, fraction = 2, message = "Minimum order amount supports at most 2 decimal places")
        BigDecimal minimumOrderAmount,

        @NotNull(message = "Maximum discount is required")
        @DecimalMin(value = "0.00", message = "Maximum discount cannot be negative")
        @Digits(integer = 12, fraction = 2, message = "Maximum discount supports at most 2 decimal places")
        BigDecimal maximumDiscount,

        @NotNull(message = "Expiry date is required")
        LocalDateTime expiryDate,

        @NotNull(message = "Usage limit is required")
        @Positive(message = "Usage limit must be positive")
        Integer usageLimit,

        @NotNull(message = "Active flag is required")
        Boolean active
) {
}
