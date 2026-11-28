package com.cravedash.order.service;

import com.cravedash.order.dto.CreateOrderRequest;
import com.cravedash.order.dto.CouponValidationResponse;
import com.cravedash.order.dto.OrderItemRequest;
import com.cravedash.order.dto.OrderResponse;
import com.cravedash.order.model.Order;
import com.cravedash.order.repository.OrderRepository;
import com.cravedash.order.repository.OrderStatusHistoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

class OrderCouponPaymentTest {

    @Test
    void sendsDiscountedAmountToPaymentServiceAndConsumesCouponAfterSuccess() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        OrderStatusHistoryRepository historyRepository = mock(OrderStatusHistoryRepository.class);
        CouponService couponService = mock(CouponService.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        DiscoveryClient discoveryClient = mock(DiscoveryClient.class);
        ServiceInstance paymentInstance = mock(ServiceInstance.class);
        when(paymentInstance.getHost()).thenReturn("localhost");
        when(paymentInstance.getPort()).thenReturn(9001);
        when(discoveryClient.getInstances(anyString())).thenReturn(List.of(paymentInstance));

        RestClient.Builder clientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(clientBuilder).build();
        server.expect(requestTo("http://localhost:9001/api/restaurants/2"))
                .andExpect(method(GET))
                .andRespond(withSuccess("""
                        {"restaurantId":2,"name":"Test","location":"Town","rating":4.5}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:9001/api/restaurants/2/menu/5"))
                .andExpect(method(GET))
                .andRespond(withSuccess("""
                        {"menuItemId":5,"restaurantId":2,"name":"Meal","description":"Test meal",
                         "price":100.00,"available":true}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:9001/api/payments"))
                .andExpect(method(POST))
                .andExpect(content().json("""
                        {"orderId":55,"amount":90.00,"paymentMethod":"CARD"}
                        """))
                .andRespond(withSuccess("""
                        {"paymentId":12,"orderId":55,"amount":90.00,"status":"SUCCESS",
                         "paymentMethod":"CARD","transactionReference":"payment-ref"}
                        """, MediaType.APPLICATION_JSON));

        when(couponService.validateForOrder("SAVE10", new BigDecimal("100.00")))
                .thenReturn(new CouponValidationResponse(
                        "SAVE10", new BigDecimal("100.00"),
                        new BigDecimal("10.00"), new BigDecimal("90.00")));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            if (order.getOrderId() == null) {
                order.setOrderId(55L);
            }
            return order;
        });

        OrderService orderService = new OrderService(
                orderRepository, historyRepository, couponService, eventPublisher, discoveryClient, clientBuilder);
        TransactionSynchronizationManager.initSynchronization();
        try {
            OrderResponse response = orderService.createOrder(new CreateOrderRequest(
                    10L, 2L, List.of(new OrderItemRequest(5L, 1)), "SAVE10"));

            server.verify();
            assertEquals(new BigDecimal("90.00"), response.totalAmount());
            assertEquals(new BigDecimal("100.00"), response.originalAmount());
            assertEquals(new BigDecimal("10.00"), response.discountAmount());
            assertEquals(new BigDecimal("90.00"), response.finalAmount());
            verify(couponService).recordSuccessfulUsage("SAVE10");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void doesNotConsumeCouponWhenPaymentFails() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        OrderStatusHistoryRepository historyRepository = mock(OrderStatusHistoryRepository.class);
        CouponService couponService = mock(CouponService.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        DiscoveryClient discoveryClient = mock(DiscoveryClient.class);
        ServiceInstance paymentInstance = mock(ServiceInstance.class);
        when(paymentInstance.getHost()).thenReturn("localhost");
        when(paymentInstance.getPort()).thenReturn(9001);
        when(discoveryClient.getInstances(anyString())).thenReturn(List.of(paymentInstance));

        RestClient.Builder clientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(clientBuilder).build();
        server.expect(requestTo("http://localhost:9001/api/restaurants/2"))
                .andRespond(withSuccess("""
                        {"restaurantId":2,"name":"Test","location":"Town","rating":4.5}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:9001/api/restaurants/2/menu/5"))
                .andRespond(withSuccess("""
                        {"menuItemId":5,"restaurantId":2,"name":"Meal","description":"Test meal",
                         "price":100.00,"available":true}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:9001/api/payments"))
                .andRespond(withSuccess("""
                        {"paymentId":12,"orderId":55,"amount":90.00,"status":"FAILED",
                         "paymentMethod":"CARD","transactionReference":"payment-ref"}
                        """, MediaType.APPLICATION_JSON));

        when(couponService.validateForOrder("SAVE10", new BigDecimal("100.00")))
                .thenReturn(new CouponValidationResponse(
                        "SAVE10", new BigDecimal("100.00"),
                        new BigDecimal("10.00"), new BigDecimal("90.00")));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            if (order.getOrderId() == null) {
                order.setOrderId(55L);
            }
            return order;
        });

        OrderService orderService = new OrderService(
                orderRepository, historyRepository, couponService, eventPublisher, discoveryClient, clientBuilder);
        OrderResponse response = orderService.createOrder(new CreateOrderRequest(
                10L, 2L, List.of(new OrderItemRequest(5L, 1)), "SAVE10"));

        server.verify();
        assertEquals(com.cravedash.order.model.OrderStatus.PAYMENT_FAILED, response.orderStatus());
        verify(couponService, never()).recordSuccessfulUsage("SAVE10");
    }
}
