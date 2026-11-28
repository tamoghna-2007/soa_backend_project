package com.cravedash.order.service;

import com.cravedash.order.dto.CreateOrderRequest;
import com.cravedash.order.dto.CouponValidationResponse;
import com.cravedash.order.dto.OrderItemRequest;
import com.cravedash.order.dto.OrderItemResponse;
import com.cravedash.order.dto.OrderResponse;
import com.cravedash.order.dto.OrderStatusHistoryResponse;
import com.cravedash.order.dto.TrackingResponse;
import com.cravedash.order.event.OrderStatusChangedEvent;
import com.cravedash.order.exception.BadRequestException;
import com.cravedash.order.exception.ResourceNotFoundException;
import com.cravedash.order.model.Order;
import com.cravedash.order.model.OrderItem;
import com.cravedash.order.model.OrderStatus;
import com.cravedash.order.model.OrderStatusHistory;
import com.cravedash.order.repository.OrderRepository;
import com.cravedash.order.repository.OrderStatusHistoryRepository;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.EnumSet;
import java.util.Set;

@Service
public class OrderService {

    private static final Logger logger = LoggerFactory.getLogger(OrderService.class);
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository statusHistoryRepository;
    private final CouponService couponService;
    private final ApplicationEventPublisher eventPublisher;
    private final DiscoveryClient discoveryClient;
    private final RestClient.Builder restClientBuilder;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.CREATED, EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, EnumSet.of(OrderStatus.PREPARING, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED),
            OrderStatus.PREPARING, EnumSet.of(OrderStatus.READY_FOR_PICKUP, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED),
            OrderStatus.READY_FOR_PICKUP, EnumSet.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, OrderStatus.CANCELLED),
            OrderStatus.OUT_FOR_DELIVERY, EnumSet.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED),
            OrderStatus.PAYMENT_FAILED, EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.DELIVERED, Set.of(),
            OrderStatus.CANCELLED, Set.of()
    );

    public OrderService(OrderRepository orderRepository, OrderStatusHistoryRepository statusHistoryRepository,
                        CouponService couponService, ApplicationEventPublisher eventPublisher, DiscoveryClient discoveryClient,
                        RestClient.Builder restClientBuilder) {
        this.orderRepository = orderRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.couponService = couponService;
        this.eventPublisher = eventPublisher;
        this.discoveryClient = discoveryClient;
        this.restClientBuilder = restClientBuilder;
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        return createOrder(request, null);
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, String authorization) {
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
        BigDecimal originalAmount = total.setScale(2, RoundingMode.HALF_UP);
        CouponValidationResponse couponApplication = request.couponCode() == null
                || request.couponCode().isBlank()
                ? null
                : couponService.validateForOrder(request.couponCode(), originalAmount);
        BigDecimal discountAmount = couponApplication == null ? ZERO : couponApplication.discountAmount();
        BigDecimal finalAmount = couponApplication == null
                ? originalAmount
                : couponApplication.finalAmount();
        order.setCouponCode(couponApplication == null ? null : couponApplication.couponCode());
        order.setOriginalAmount(originalAmount);
        order.setDiscountAmount(discountAmount);
        order.setTotalAmount(finalAmount);

        Order savedOrder = orderRepository.save(order);
        statusHistoryRepository.save(new OrderStatusHistory(
                savedOrder.getOrderId(), OrderStatus.CREATED, "Order created"));
        publishStatusChanged(savedOrder, OrderStatus.CREATED, authorization);

        PaymentRequest paymentRequest = new PaymentRequest(savedOrder.getOrderId(), savedOrder.getTotalAmount(), PaymentMethod.CARD);
        PaymentResponse paymentResponse = createPayment(paymentRequest);

        if (paymentResponse != null && paymentResponse.status() == PaymentStatus.SUCCESS) {
            registerPaymentReconciliation(savedOrder, paymentResponse);
            if (savedOrder.getCouponCode() != null) {
                couponService.recordSuccessfulUsage(savedOrder.getCouponCode());
            }
            changeStatus(savedOrder, OrderStatus.CONFIRMED, "Payment successful", authorization);
        } else {
            changeStatus(savedOrder, OrderStatus.PAYMENT_FAILED, "Payment failed", authorization);
        }

        return toResponse(savedOrder);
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
        return updateOrderStatus(orderId, status, null);
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, OrderStatus status, String authorization) {
        if (status == null) {
            throw new BadRequestException("Invalid status request");
        }
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        changeStatus(order, status, "Order status updated to " + status, authorization);
        return toResponse(order);
    }

    public TrackingResponse getTracking(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));

        List<OrderStatusHistoryResponse> history = statusHistoryRepository
                .findByOrderIdOrderByUpdatedAtAscIdAsc(orderId)
                .stream()
                .map(entry -> new OrderStatusHistoryResponse(
                        entry.getId(), entry.getOrderId(), entry.getStatus(),
                        entry.getDescription(), entry.getUpdatedAt()))
                .toList();

        return new TrackingResponse(order.getOrderId(), order.getOrderStatus(), history);
    }

    private void changeStatus(Order order, OrderStatus requestedStatus, String description, String authorization) {
        OrderStatus currentStatus = order.getOrderStatus();
        if (currentStatus == requestedStatus) {
            throw new BadRequestException("Order is already in status " + requestedStatus);
        }

        Set<OrderStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowed.contains(requestedStatus)) {
            throw new BadRequestException(
                    "Invalid status transition from " + currentStatus + " to " + requestedStatus);
        }

        order.setOrderStatus(requestedStatus);
        orderRepository.save(order);
        statusHistoryRepository.save(new OrderStatusHistory(order.getOrderId(), requestedStatus, description));
        publishStatusChanged(order, requestedStatus, authorization);
    }

    private void publishStatusChanged(Order order, OrderStatus status, String authorization) {
        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                order.getOrderId(), order.getUserId(), status, authorization));
    }

    private void registerPaymentReconciliation(Order order, PaymentResponse paymentResponse) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            logger.error("Payment {} succeeded for order {} without an active local transaction; reconcile manually",
                    paymentResponse.paymentId(), order.getOrderId());
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    logger.error("Payment {} ({}) succeeded for order {}, but the order transaction rolled back. "
                                    + "Reconcile this payment through the Payment Service.",
                            paymentResponse.paymentId(), paymentResponse.transactionReference(), order.getOrderId());
                }
            }
        });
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

        BigDecimal originalAmount = order.getOriginalAmount() == null
                ? order.getTotalAmount()
                : order.getOriginalAmount();
        BigDecimal discountAmount = order.getDiscountAmount() == null
                ? ZERO
                : order.getDiscountAmount();
        return new OrderResponse(order.getOrderId(), order.getUserId(), order.getRestaurantId(), order.getTotalAmount(),
                order.getOrderStatus(), order.getCreatedAt(), items, order.getCouponCode(),
                originalAmount, discountAmount, order.getTotalAmount());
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
