package com.cravedash.payment.dto;

import com.cravedash.payment.model.PaymentMethod;
import com.cravedash.payment.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(Long paymentId, Long orderId, BigDecimal amount, PaymentStatus status, PaymentMethod paymentMethod,
                             String transactionReference, LocalDateTime createdAt) {
}
