package com.cravedash.order.event;

import com.cravedash.order.model.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
public class OrderNotificationListener {

    private static final Logger logger = LoggerFactory.getLogger(OrderNotificationListener.class);

    private final DiscoveryClient discoveryClient;
    private final RestClient.Builder restClientBuilder;

    public OrderNotificationListener(DiscoveryClient discoveryClient, RestClient.Builder restClientBuilder) {
        this.discoveryClient = discoveryClient;
        this.restClientBuilder = restClientBuilder;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        NotificationContent content = notificationContent(event.orderId(), event.status());
        if (content == null) {
            return;
        }

        NotificationPayload request = new NotificationPayload(
                event.userId(), event.orderId(), content.title(), content.message());

        try {
            List<ServiceInstance> instances = discoveryClient.getInstances("notification-service");
            if (instances == null || instances.isEmpty()) {
                logger.warn("Cannot notify user {} about order {}: notification-service is not registered",
                        event.userId(), event.orderId());
                return;
            }
            ServiceInstance instance = instances.getFirst();
            RestClient.RequestBodySpec requestSpec = restClientBuilder.build()
                    .post()
                    .uri("http://" + instance.getHost() + ":" + instance.getPort() + "/api/notifications")
                    .body(request);
            if (event.authorization() != null && !event.authorization().isBlank()) {
                requestSpec.header(HttpHeaders.AUTHORIZATION, event.authorization());
            }
            requestSpec.retrieve().toBodilessEntity();
        } catch (RestClientException | IllegalStateException exception) {
            logger.warn("Failed to send {} notification for order {} to notification-service",
                    event.status(), event.orderId(), exception);
        }
    }

    private NotificationContent notificationContent(Long orderId, OrderStatus status) {
        return switch (status) {
            case CREATED -> new NotificationContent(
                    "Order placed", "Your order #" + orderId + " has been placed.");
            case CONFIRMED -> new NotificationContent(
                    "Order confirmed", "Your order #" + orderId + " has been confirmed.");
            case PREPARING -> new NotificationContent(
                    "Order being prepared", "The restaurant is preparing your order #" + orderId + ".");
            case READY_FOR_PICKUP -> new NotificationContent(
                    "Order ready for pickup", "Your order #" + orderId + " is ready for pickup.");
            case OUT_FOR_DELIVERY -> new NotificationContent(
                    "Order out for delivery", "Your order #" + orderId + " is on its way.");
            case DELIVERED -> new NotificationContent(
                    "Order delivered", "Your order #" + orderId + " has been delivered.");
            case CANCELLED -> new NotificationContent(
                    "Order cancelled", "Your order #" + orderId + " has been cancelled.");
            case PAYMENT_FAILED -> null;
        };
    }

    private record NotificationContent(String title, String message) {
    }

    private record NotificationPayload(Long userId, Long orderId, String title, String message) {
    }
}
