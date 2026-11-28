package com.cravedash.order.repository;

import com.cravedash.order.model.OrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {
    List<OrderStatusHistory> findByOrderIdOrderByUpdatedAtAscIdAsc(Long orderId);

    List<OrderStatusHistory> findByOrderIdOrderByUpdatedAtAsc(Long orderId);
}
