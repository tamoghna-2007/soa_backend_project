package com.cravedash.order.service;

import com.cravedash.order.dto.CreateOrderRequest;
import com.cravedash.order.dto.OrderItemRequest;
import com.cravedash.order.dto.OrderItemResponse;
import com.cravedash.order.dto.OrderResponse;
import com.cravedash.order.exception.BadRequestException;
import com.cravedash.order.exception.ResourceNotFoundException;
import com.cravedash.order.model.Order;
import com.cravedash.order.model.OrderItem;
import com.cravedash.order.model.OrderStatus;
import com.cravedash.order.repository.OrderRepository;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final DiscoveryClient discoveryClient;
    private final RestClient.Builder restClientBuilder;

    public OrderService(OrderRepository orderRepository, DiscoveryClient discoveryClient, RestClient.Builder restClientBuilder) {
        this.orderRepository = orderRepository;
        this.discoveryClient = discoveryClient;
        this.restClientBuilder = restClientBuilder;
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        if (request.items() == null || request.items().isEmpty()) {
            throw new BadRequestException("Order must contain at least one item");
        }

        RestaurantResponse restaurant = fetchRestaurant(request.restaurantId());
        Order order = new Order();
        order.setUserId(request.userId());
        order.setRestaurantId(request.restaurantId());
        order.setOrderStatus(OrderStatus.CREATED);

        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (OrderItemRequest itemRequest : request.items()) {
            MenuItemResponse menuItem = fetchMenuItem(request.restaurantId(), itemRequest.menuItemId());
            if (!menuItem.available()) {
                throw new BadRequestException("Menu item is currently unavailable: " + menuItem.name());
            }

            BigDecimal lineTotal = menuItem.price().multiply(BigDecimal.valueOf(itemRequest.quantity()));
            total = total.add(lineTotal);

            OrderItem orderItem = new OrderItem();
            orderItem.setMenuItemId(itemRequest.menuItemId());
            orderItem.setQuantity(itemRequest.quantity());
            orderItem.setUnitPrice(menuItem.price());
            orderItem.setOrder(order);
            items.add(orderItem);
        }

        order.setItems(items);
        order.setTotalAmount(total);

        Order savedOrder = orderRepository.save(order);

        PaymentRequest paymentRequest = new PaymentRequest(savedOrder.getOrderId(), savedOrder.getTotalAmount(), PaymentMethod.CARD);
        PaymentResponse paymentResponse = createPayment(paymentRequest);

        if (paymentResponse != null && paymentResponse.status() == PaymentStatus.SUCCESS) {
            savedOrder.setOrderStatus(OrderStatus.CONFIRMED);
        } else {
            savedOrder.setOrderStatus(OrderStatus.PAYMENT_FAILED);
        }

        return toResponse(orderRepository.save(savedOrder));
    }

    public OrderResponse getOrderById(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        return toResponse(order);
    }

    public List<OrderResponse> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, OrderStatus status) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        order.setOrderStatus(status);
        return toResponse(orderRepository.save(order));
    }

    private RestaurantResponse fetchRestaurant(Long restaurantId) {
        return restClientBuilder.build()
                .get()
                .uri(serviceUri("restaurant-service") + "/api/restaurants/{id}", restaurantId)
                .retrieve()
                .body(RestaurantResponse.class);
    }

    private MenuItemResponse fetchMenuItem(Long restaurantId, Long menuItemId) {
        return restClientBuilder.build()
                .get()
                .uri(serviceUri("restaurant-service") + "/api/restaurants/{restaurantId}/menu/{menuItemId}", restaurantId, menuItemId)
                .retrieve()
                .body(MenuItemResponse.class);
    }

    private PaymentResponse createPayment(PaymentRequest paymentRequest) {
        return restClientBuilder.build()
                .post()
                .uri(serviceUri("payment-service") + "/api/payments")
                .body(paymentRequest)
                .retrieve()
                .body(PaymentResponse.class);
    }

    private String serviceUri(String serviceName) {
        List<ServiceInstance> instances = discoveryClient.getInstances(serviceName);
        if (instances == null || instances.isEmpty()) {
            throw new ResourceNotFoundException("Service not registered: " + serviceName);
        }

        ServiceInstance instance = instances.getFirst();
        return "http://" + instance.getHost() + ":" + instance.getPort();
    }

    private OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(item.getOrderItemId(), item.getMenuItemId(), item.getQuantity(), item.getUnitPrice()))
                .toList();

        return new OrderResponse(order.getOrderId(), order.getUserId(), order.getRestaurantId(), order.getTotalAmount(),
                order.getOrderStatus(), order.getCreatedAt(), items);
    }
}

record RestaurantResponse(Long restaurantId, String name, String location, Double rating) {
}

record MenuItemResponse(Long menuItemId, Long restaurantId, String name, String description, java.math.BigDecimal price, boolean available) {
}

record PaymentRequest(Long orderId, java.math.BigDecimal amount, PaymentMethod paymentMethod) {
}

record PaymentResponse(Long paymentId, Long orderId, java.math.BigDecimal amount, PaymentStatus status,
                      PaymentMethod paymentMethod, String transactionReference, java.time.LocalDateTime createdAt) {
}

enum PaymentMethod {
    CARD,
    UPI,
    CASH
}

enum PaymentStatus {
    PENDING,
    SUCCESS,
    FAILED
}
