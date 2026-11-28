package com.cravedash.order;

import com.cravedash.order.event.OrderNotificationListener;
import com.cravedash.order.event.OrderStatusChangedEvent;
import com.cravedash.order.model.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OrderNotificationListenerTests {

    @Test
    void postsStatusNotificationUsingDiscoveredServiceAndForwardedToken() {
        DiscoveryClient discoveryClient = mock(DiscoveryClient.class);
        ServiceInstance instance = new DefaultServiceInstance(
                "notification-service-1", "notification-service", "localhost", 8085, false);
        when(discoveryClient.getInstances("notification-service")).thenReturn(List.of(instance));

        RestClient.Builder restClientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restClientBuilder).build();
        server.expect(requestTo("http://localhost:8085/api/notifications"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(content().json("""
                        {
                          "userId": 10,
                          "orderId": 55,
                          "title": "Order confirmed",
                          "message": "Your order #55 has been confirmed."
                        }
                        """))
                .andRespond(withSuccess());

        OrderNotificationListener listener = new OrderNotificationListener(discoveryClient, restClientBuilder);
        listener.onOrderStatusChanged(new OrderStatusChangedEvent(
                55L, 10L, OrderStatus.CONFIRMED, "Bearer test-token"));

        server.verify();
    }

    @Test
    void notificationServiceFailureDoesNotEscapeListener() {
        DiscoveryClient discoveryClient = mock(DiscoveryClient.class);
        ServiceInstance instance = new DefaultServiceInstance(
                "notification-service-1", "notification-service", "localhost", 8085, false);
        when(discoveryClient.getInstances("notification-service")).thenReturn(List.of(instance));

        RestClient.Builder restClientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restClientBuilder).build();
        server.expect(requestTo("http://localhost:8085/api/notifications"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        OrderNotificationListener listener = new OrderNotificationListener(discoveryClient, restClientBuilder);

        assertDoesNotThrow(() -> listener.onOrderStatusChanged(new OrderStatusChangedEvent(
                55L, 10L, OrderStatus.PREPARING, null)));

        server.verify();
    }

    @Test
    void skipsNotificationForStatusWithoutNotificationEvent() {
        DiscoveryClient discoveryClient = mock(DiscoveryClient.class);
        OrderNotificationListener listener = new OrderNotificationListener(
                discoveryClient, RestClient.builder());

        listener.onOrderStatusChanged(new OrderStatusChangedEvent(
                55L, 10L, OrderStatus.PAYMENT_FAILED, null));

        verify(discoveryClient, org.mockito.Mockito.never()).getInstances("notification-service");
    }
}
