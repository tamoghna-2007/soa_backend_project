package com.cravedash.order;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.web.client.RestClient;

import com.cravedash.order.dto.TrackingResponse;
import com.cravedash.order.exception.BadRequestException;
import com.cravedash.order.exception.ResourceNotFoundException;
import com.cravedash.order.model.Order;
import com.cravedash.order.model.OrderStatus;
import com.cravedash.order.model.OrderStatusHistory;
import com.cravedash.order.repository.OrderRepository;
import com.cravedash.order.repository.OrderStatusHistoryRepository;
import com.cravedash.order.service.CouponService;
import com.cravedash.order.service.OrderService;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderServiceApplicationTests {

	@Test
	void acceptsValidStatusTransitionAndCreatesHistory() {
		OrderRepository orderRepository = Mockito.mock(OrderRepository.class);
		OrderStatusHistoryRepository historyRepository = Mockito.mock(OrderStatusHistoryRepository.class);
		ApplicationEventPublisher eventPublisher = Mockito.mock(ApplicationEventPublisher.class);

		Order order = new Order();
		order.setOrderId(1L);
		order.setUserId(10L);
		order.setRestaurantId(2L);
		order.setOrderStatus(OrderStatus.CREATED);
		Mockito.when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
		Mockito.when(orderRepository.save(order)).thenReturn(order);

		OrderService service = new OrderService(orderRepository, historyRepository, Mockito.mock(CouponService.class), eventPublisher,
				Mockito.mock(DiscoveryClient.class), RestClient.builder());

		service.updateOrderStatus(1L, OrderStatus.CONFIRMED);

		assertEquals(OrderStatus.CONFIRMED, order.getOrderStatus());
		Mockito.verify(historyRepository).save(Mockito.argThat(history ->
				history.getOrderId().equals(1L)
						&& history.getStatus() == OrderStatus.CONFIRMED));
		Mockito.verify(eventPublisher).publishEvent(Mockito.<Object>argThat(event ->
				event instanceof com.cravedash.order.event.OrderStatusChangedEvent statusEvent
						&& statusEvent.status() == OrderStatus.CONFIRMED
						&& statusEvent.userId().equals(10L)));
	}

	@Test
	void rejectsInvalidStatusTransition() {
		OrderRepository orderRepository = Mockito.mock(OrderRepository.class);
		OrderStatusHistoryRepository historyRepository = Mockito.mock(OrderStatusHistoryRepository.class);
		ApplicationEventPublisher eventPublisher = Mockito.mock(ApplicationEventPublisher.class);

		Order order = new Order();
		order.setOrderId(1L);
		order.setOrderStatus(OrderStatus.CREATED);
		Mockito.when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

		OrderService service = new OrderService(orderRepository, historyRepository, Mockito.mock(CouponService.class), eventPublisher,
				Mockito.mock(DiscoveryClient.class), RestClient.builder());

		assertThrows(BadRequestException.class,
				() -> service.updateOrderStatus(1L, OrderStatus.DELIVERED));
		Mockito.verify(historyRepository, Mockito.never()).save(Mockito.any());
	}

	@Test
	void rejectsTerminalStatusTransitions() {
		OrderRepository orderRepository = Mockito.mock(OrderRepository.class);
		OrderStatusHistoryRepository historyRepository = Mockito.mock(OrderStatusHistoryRepository.class);
		ApplicationEventPublisher eventPublisher = Mockito.mock(ApplicationEventPublisher.class);

		Order order = new Order();
		order.setOrderId(1L);
		order.setOrderStatus(OrderStatus.DELIVERED);
		Mockito.when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

		OrderService service = new OrderService(orderRepository, historyRepository, Mockito.mock(CouponService.class), eventPublisher,
				Mockito.mock(DiscoveryClient.class), RestClient.builder());

		assertThrows(BadRequestException.class,
				() -> service.updateOrderStatus(1L, OrderStatus.CONFIRMED));
	}

	@Test
	void returnsChronologicalTrackingHistory() {
		OrderRepository orderRepository = Mockito.mock(OrderRepository.class);
		OrderStatusHistoryRepository historyRepository = Mockito.mock(OrderStatusHistoryRepository.class);
		ApplicationEventPublisher eventPublisher = Mockito.mock(ApplicationEventPublisher.class);

		Order order = new Order();
		order.setOrderId(1L);
		order.setOrderStatus(OrderStatus.PREPARING);
		Mockito.when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
		Mockito.when(historyRepository.findByOrderIdOrderByUpdatedAtAscIdAsc(1L))
				.thenReturn(List.of(
						new OrderStatusHistory(1L, OrderStatus.CREATED, "Order created"),
						new OrderStatusHistory(1L, OrderStatus.CONFIRMED, "Payment successful"),
						new OrderStatusHistory(1L, OrderStatus.PREPARING, "Status updated")
				));

		OrderService service = new OrderService(orderRepository, historyRepository, Mockito.mock(CouponService.class), eventPublisher,
				Mockito.mock(DiscoveryClient.class), RestClient.builder());

		TrackingResponse response = service.getTracking(1L);

		assertEquals(1L, response.orderId());
		assertEquals(OrderStatus.PREPARING, response.currentStatus());
		assertEquals(3, response.history().size());
		assertEquals(OrderStatus.CREATED, response.history().get(0).status());
	}

	@Test
	void returnsNotFoundForMissingOrder() {
		OrderRepository orderRepository = Mockito.mock(OrderRepository.class);
		OrderStatusHistoryRepository historyRepository = Mockito.mock(OrderStatusHistoryRepository.class);
		ApplicationEventPublisher eventPublisher = Mockito.mock(ApplicationEventPublisher.class);
		Mockito.when(orderRepository.findById(99L)).thenReturn(Optional.empty());

		OrderService service = new OrderService(orderRepository, historyRepository, Mockito.mock(CouponService.class), eventPublisher,
				Mockito.mock(DiscoveryClient.class), RestClient.builder());

		assertThrows(ResourceNotFoundException.class,
				() -> service.updateOrderStatus(99L, OrderStatus.CONFIRMED));
	}
}
