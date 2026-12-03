package com.smartmenu.repository;

import com.smartmenu.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Order Repository
 */
@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    
    // Find all orders for a restaurant
    List<Order> findByUserId(String userId);
    
    // Find orders by status
    List<Order> findByUserIdAndStatus(String userId, Order.OrderStatus status);
    
    // Find orders for a specific table
    List<Order> findByTableId(Long tableId);
    
    // Find orders for a restaurant ordered by most recent
    List<Order> findTop10ByUserIdOrderByCreatedAtDesc(String userId);

    List<Order> findByUserIdAndCreatedAtBetween(String userId, LocalDateTime start, LocalDateTime end);

    // Find orders by status, ordered by creation date
    List<Order> findByUserIdAndStatusOrderByCreatedAtDesc(String userId, Order.OrderStatus status);
    
    // Find order by order number (for customer tracking)
    Optional<Order> findByOrderNumber(String orderNumber);
    
    // Find orders by device ID (customer's orders)
    List<Order> findByDeviceId(String deviceId);
    
    // Count methods for dashboard statistics
    long countByUserId(String userId);
    long countByUserIdAndStatus(String userId, Order.OrderStatus status);

    // Platform owner analytics queries
    long countByStatus(Order.OrderStatus status);

    List<Order> findByCreatedAtBetweenOrderByCreatedAtAsc(LocalDateTime start, LocalDateTime end);

    @Query("SELECT COALESCE(SUM(o.total), 0) FROM Order o WHERE o.status <> com.smartmenu.model.Order$OrderStatus.CANCELLED")
    BigDecimal sumTotalRevenueExcludingCancelled();

    @Query("SELECT COALESCE(SUM(o.total), 0) FROM Order o WHERE o.status <> com.smartmenu.model.Order$OrderStatus.CANCELLED AND o.createdAt >= :start AND o.createdAt < :end")
    BigDecimal sumRevenueBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT o.userId, COUNT(o), COALESCE(SUM(CASE WHEN o.status <> com.smartmenu.model.Order$OrderStatus.CANCELLED THEN o.total ELSE 0 END), 0), SUM(CASE WHEN o.status = com.smartmenu.model.Order$OrderStatus.COMPLETED THEN 1 ELSE 0 END), MAX(o.createdAt) FROM Order o GROUP BY o.userId")
    List<Object[]> getOrderStatsByUser();

    @Query("SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status")
    List<Object[]> countOrdersGroupedByStatus();
}
