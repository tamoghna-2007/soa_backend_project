package com.cravedash.order.controller;

import com.cravedash.order.dto.CreateOrderRequest;
import com.cravedash.order.dto.OrderResponse;
import com.cravedash.order.dto.TrackingResponse;
import com.cravedash.order.dto.OrderStatusUpdateRequest;
import com.cravedash.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request,
                                                     @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                                     String authorization) {
        return new ResponseEntity<>(orderService.createOrder(request, authorization), HttpStatus.CREATED);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.getOrderById(orderId));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<OrderResponse>> getOrdersByUserId(@PathVariable Long userId) {
        return ResponseEntity.ok(orderService.getOrdersByUserId(userId));
    }

    @PutMapping("/{orderId}/status")
    public ResponseEntity<OrderResponse> updateOrderStatus(@PathVariable Long orderId,
                                                         @Valid @RequestBody OrderStatusUpdateRequest request,
                                                         @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                                         String authorization) {
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, request.orderStatus(), authorization));
    }

    @GetMapping("/{orderId}/tracking")
    public ResponseEntity<TrackingResponse> getTracking(@PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.getTracking(orderId));
    }

    @GetMapping("/{orderId}/status")
    public ResponseEntity<TrackingResponse> getStatus(@PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.getTracking(orderId));
    }
}
