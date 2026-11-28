package com.cravedash.order;

import com.cravedash.order.dto.CouponRequest;
import com.cravedash.order.dto.CouponValidationRequest;
import com.cravedash.order.service.CouponService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:order_coupon_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "eureka.client.enabled=false",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false",
        "jwt.secret=01234567890123456789012345678901"
})
class CouponPersistenceIntegrationTest {

    @Autowired
    private CouponService couponService;

    @Test
    void persistsCouponAndValidatesItUsingTheLockedRepositoryQuery() {
        couponService.createCoupon(new CouponRequest(
                " db20 ", new BigDecimal("20"), BigDecimal.ZERO, new BigDecimal("15.00"),
                LocalDateTime.now().plusDays(2), 3, true));

        var result = couponService.validateForOrder("DB20", new BigDecimal("100.00"));

        assertEquals(new BigDecimal("15.00"), result.discountAmount());
        assertEquals(new BigDecimal("85.00"), result.finalAmount());
        assertEquals(1, couponService.getAllCoupons().size());

        couponService.recordSuccessfulUsage("DB20");
        assertEquals(1, couponService.getAllCoupons().getFirst().usedCount());
    }

    @Test
    void publicValidationDoesNotIncreaseUsageCount() {
        var coupon = couponService.createCoupon(new CouponRequest(
                " CHECK ", new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("50.00"),
                LocalDateTime.now().plusDays(2), 3, true));

        couponService.validateCoupon(new CouponValidationRequest("CHECK", new BigDecimal("20.00")));

        assertEquals(0, coupon.usedCount());
    }
}
