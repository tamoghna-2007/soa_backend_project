package com.cravedash.order.service;

import com.cravedash.order.dto.CouponRequest;
import com.cravedash.order.dto.CouponResponse;
import com.cravedash.order.dto.CouponValidationRequest;
import com.cravedash.order.dto.CouponValidationResponse;
import com.cravedash.order.exception.BadRequestException;
import com.cravedash.order.exception.ConflictException;
import com.cravedash.order.exception.ResourceNotFoundException;
import com.cravedash.order.model.Coupon;
import com.cravedash.order.repository.CouponRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CouponService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CouponRepository couponRepository;

    public CouponService(CouponRepository couponRepository) {
        this.couponRepository = couponRepository;
    }

    @Transactional
    public CouponResponse createCoupon(CouponRequest request) {
        String code = normalizeCode(request.code());
        if (couponRepository.existsByCode(code)) {
            throw new ConflictException("Coupon code already exists: " + code);
        }

        Coupon coupon = new Coupon();
        applyRequest(coupon, request, code);
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> getAllCoupons() {
        return couponRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> getActiveCoupons() {
        return couponRepository.findAllByActiveTrue().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CouponResponse getCouponById(Long id) {
        return toResponse(findCouponById(id));
    }

    @Transactional
    public CouponResponse updateCoupon(Long id, CouponRequest request) {
        Coupon coupon = findCouponById(id);
        String code = normalizeCode(request.code());
        couponRepository.findByCode(code)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ConflictException("Coupon code already exists: " + code);
                });

        applyRequest(coupon, request, code);
        return toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public void deleteCoupon(Long id) {
        Coupon coupon = findCouponById(id);
        couponRepository.delete(coupon);
    }

    @Transactional(readOnly = true)
    public CouponValidationResponse validateCoupon(CouponValidationRequest request) {
        Coupon coupon = couponRepository.findByCode(normalizeCode(request.couponCode()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Coupon not found: " + normalizeCode(request.couponCode())));
        return validateAndCalculate(coupon, request.orderSubtotal());
    }

    @Transactional
    public CouponValidationResponse validateForOrder(String code, BigDecimal orderSubtotal) {
        String normalizedCode = normalizeCode(code);
        Coupon coupon = couponRepository.findByCodeForUpdate(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found: " + normalizedCode));
        return validateAndCalculate(coupon, orderSubtotal);
    }

    @Transactional
    public void recordSuccessfulUsage(String code) {
        String normalizedCode = normalizeCode(code);
        Coupon coupon = couponRepository.findByCodeForUpdate(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found: " + normalizedCode));
        if (coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new BadRequestException("Coupon usage limit has been reached");
        }
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);
    }

    public BigDecimal calculateDiscount(BigDecimal subtotal, BigDecimal discountPercentage,
                                        BigDecimal maximumDiscount) {
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) < 0
                || discountPercentage == null
                || discountPercentage.compareTo(BigDecimal.ONE) < 0
                || discountPercentage.compareTo(ONE_HUNDRED) > 0
                || maximumDiscount == null || maximumDiscount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Invalid coupon discount values");
        }

        BigDecimal subtotalAmount = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal percentageDiscount = subtotalAmount.multiply(discountPercentage)
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        return percentageDiscount.min(maximumDiscount).min(subtotalAmount)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private CouponValidationResponse validateAndCalculate(Coupon coupon, BigDecimal subtotal) {
        if (!coupon.isActive()) {
            throw new BadRequestException("Coupon is inactive");
        }
        if (!coupon.getExpiryDate().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Coupon has expired");
        }
        if (subtotal.compareTo(coupon.getMinimumOrderAmount()) < 0) {
            throw new BadRequestException("Order subtotal does not meet the coupon minimum");
        }
        if (coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new BadRequestException("Coupon usage limit has been reached");
        }

        BigDecimal originalAmount = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountAmount = calculateDiscount(
                originalAmount, coupon.getDiscountPercentage(), coupon.getMaximumDiscount());
        BigDecimal finalAmount = originalAmount.subtract(discountAmount)
                .setScale(2, RoundingMode.HALF_UP);
        return new CouponValidationResponse(
                coupon.getCode(), originalAmount, discountAmount, finalAmount);
    }

    private Coupon findCouponById(Long id) {
        return couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found with id: " + id));
    }

    private String normalizeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Coupon code is required");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private void applyRequest(Coupon coupon, CouponRequest request, String code) {
        coupon.setCode(code);
        coupon.setDiscountPercentage(request.discountPercentage());
        coupon.setMinimumOrderAmount(request.minimumOrderAmount());
        coupon.setMaximumDiscount(request.maximumDiscount());
        coupon.setExpiryDate(request.expiryDate());
        coupon.setUsageLimit(request.usageLimit());
        coupon.setActive(request.active());
    }

    private CouponResponse toResponse(Coupon coupon) {
        return new CouponResponse(
                coupon.getId(),
                coupon.getCode(),
                coupon.getDiscountPercentage(),
                coupon.getMinimumOrderAmount(),
                coupon.getMaximumDiscount(),
                coupon.getExpiryDate(),
                coupon.getUsageLimit(),
                coupon.getUsedCount(),
                coupon.isActive(),
                coupon.getCreatedAt()
        );
    }
}
