package com.cravedash.order;

import com.cravedash.order.dto.CouponValidationRequest;
import com.cravedash.order.exception.BadRequestException;
import com.cravedash.order.exception.ConflictException;
import com.cravedash.order.exception.ResourceNotFoundException;
import com.cravedash.order.dto.CouponRequest;
import com.cravedash.order.model.Coupon;
import com.cravedash.order.repository.CouponRepository;
import com.cravedash.order.service.CouponService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CouponServiceTest {

    private final CouponRepository repository = mock(CouponRepository.class);
    private final CouponService service = new CouponService(repository);

    @Test
    void appliesPercentageAndCapsMaximumDiscountWithoutConsumingCoupon() {
        Coupon coupon = coupon("SAVE20", true, LocalDateTime.now().plusDays(1), 0, 3);
        coupon.setDiscountPercentage(new BigDecimal("20"));
        coupon.setMinimumOrderAmount(new BigDecimal("0"));
        coupon.setMaximumDiscount(new BigDecimal("10.00"));
        when(repository.findByCode("SAVE20")).thenReturn(Optional.of(coupon));

        var result = service.validateCoupon(new CouponValidationRequest(" save20 ", new BigDecimal("100.00")));

        assertEquals(new BigDecimal("100.00"), result.originalAmount());
        assertEquals(new BigDecimal("10.00"), result.discountAmount());
        assertEquals(new BigDecimal("90.00"), result.finalAmount());
        assertEquals("SAVE20", result.couponCode());
        assertEquals(0, coupon.getUsedCount());
        verify(repository, never()).save(coupon);
    }

    @Test
    void rejectsExpiredCoupon() {
        Coupon coupon = coupon("OLD", true, LocalDateTime.now().minusSeconds(1), 0, 1);
        when(repository.findByCode("OLD")).thenReturn(Optional.of(coupon));

        assertThrows(BadRequestException.class, () -> service.validateCoupon(
                new CouponValidationRequest("OLD", new BigDecimal("50.00"))));
    }

    @Test
    void rejectsInactiveCouponAndInsufficientSubtotal() {
        Coupon inactive = coupon("INACTIVE", false, LocalDateTime.now().plusDays(1), 0, 1);
        when(repository.findByCode("INACTIVE")).thenReturn(Optional.of(inactive));
        assertThrows(BadRequestException.class, () -> service.validateCoupon(
                new CouponValidationRequest("INACTIVE", new BigDecimal("50.00"))));

        Coupon minimum = coupon("MINIMUM", true, LocalDateTime.now().plusDays(1), 0, 1);
        minimum.setMinimumOrderAmount(new BigDecimal("100"));
        when(repository.findByCode("MINIMUM")).thenReturn(Optional.of(minimum));
        assertThrows(BadRequestException.class, () -> service.validateCoupon(
                new CouponValidationRequest("MINIMUM", new BigDecimal("50.00"))));
    }

    @Test
    void rejectsExhaustedOrUnknownCoupon() {
        Coupon exhausted = coupon("USED", true, LocalDateTime.now().plusDays(1), 1, 1);
        when(repository.findByCode("USED")).thenReturn(Optional.of(exhausted));
        assertThrows(BadRequestException.class, () -> service.validateCoupon(
                new CouponValidationRequest("USED", new BigDecimal("50.00"))));

        when(repository.findByCode("MISSING")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.validateCoupon(
                new CouponValidationRequest("MISSING", new BigDecimal("50.00"))));
    }

    @Test
    void createsNormalizedCouponAndRejectsDuplicateCode() {
        CouponRequest request = request(" save20 ");
        when(repository.existsByCode("SAVE20")).thenReturn(false);
        when(repository.save(org.mockito.ArgumentMatchers.any(Coupon.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.createCoupon(request);

        assertEquals("SAVE20", result.code());
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(coupon ->
                coupon.getCode().equals("SAVE20") && coupon.getUsedCount() == 0));
        when(repository.existsByCode("SAVE20")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.createCoupon(request));
    }

    @Test
    void updatesAndDeletesExistingCoupon() {
        Coupon coupon = coupon("OLD", true, LocalDateTime.now().plusDays(1), 0, 5);
        when(repository.findById(7L)).thenReturn(Optional.of(coupon));
        when(repository.findByCode("NEW")).thenReturn(Optional.empty());
        when(repository.save(coupon)).thenReturn(coupon);

        var updated = service.updateCoupon(7L, request("NEW"));

        assertEquals("NEW", updated.code());
        service.deleteCoupon(7L);
        verify(repository).delete(coupon);
    }

    private CouponRequest request(String code) {
        return new CouponRequest(
                code, new BigDecimal("20"), BigDecimal.ZERO, new BigDecimal("25"),
                LocalDateTime.now().plusDays(2), 5, true);
    }

    private Coupon coupon(String code, boolean active, LocalDateTime expiry, int usedCount, int usageLimit) {
        Coupon coupon = new Coupon();
        coupon.setCode(code);
        coupon.setDiscountPercentage(new BigDecimal("10"));
        coupon.setMinimumOrderAmount(BigDecimal.ZERO);
        coupon.setMaximumDiscount(new BigDecimal("100"));
        coupon.setExpiryDate(expiry);
        coupon.setUsageLimit(usageLimit);
        coupon.setUsedCount(usedCount);
        coupon.setActive(active);
        return coupon;
    }
}
