package com.cravedash.order;

import com.cravedash.order.controller.CouponController;
import com.cravedash.order.dto.CouponResponse;
import com.cravedash.order.security.JwtAuthenticationFilter;
import com.cravedash.order.security.SecurityConfig;
import com.cravedash.order.service.CouponService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CouponController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
@TestPropertySource(properties = "jwt.secret=01234567890123456789012345678901")
class CouponControllerSecurityTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CouponService couponService;

    @Test
    void couponCreationRequiresAdministratorRole() throws Exception {
        String request = """
                {"code":"SAVE10","discountPercentage":10,"minimumOrderAmount":0,
                 "maximumDiscount":20,"expiryDate":"2030-01-01T00:00:00",
                 "usageLimit":10,"active":true}
                """;

        mockMvc.perform(post("/api/coupons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/coupons")
                        .header("Authorization", "Bearer " + token("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        when(couponService.createCoupon(any())).thenReturn(new CouponResponse(
                1L, "SAVE10", BigDecimal.TEN, BigDecimal.ZERO, new BigDecimal("20.00"),
                LocalDateTime.of(2030, 1, 1, 0, 0), 10, 0, true,
                LocalDateTime.of(2026, 1, 1, 0, 0)));
        mockMvc.perform(post("/api/coupons")
                        .header("Authorization", "Bearer " + token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());
    }

    private String token(String role) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject("test-user")
                .claim("userId", 10L)
                .claim("role", role)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }
}
