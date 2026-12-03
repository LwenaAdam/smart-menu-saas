package com.smartmenu.controller;

import com.smartmenu.model.Feedback;
import com.smartmenu.model.Order;
import com.smartmenu.repository.FeedbackRepository;
import com.smartmenu.repository.MenuItemRepository;
import com.smartmenu.repository.OrderRepository;
import com.smartmenu.repository.TableRepository;
import com.smartmenu.security.UserDetailsImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Dashboard Controller - Provides statistics, reports, and summary data
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final OrderRepository orderRepository;
    private final MenuItemRepository menuItemRepository;
    private final TableRepository tableRepository;
    private final FeedbackRepository feedbackRepository;

    /**
     * GET /api/dashboard/stats
     * Returns dashboard statistics for the authenticated user
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getDashboardStats(
            @AuthenticationPrincipal UserDetailsImpl currentUser
    ) {
        String userId = currentUser.getId();

        long totalOrders = orderRepository.countByUserId(userId);
        long pendingOrders = orderRepository.countByUserIdAndStatus(userId, Order.OrderStatus.PENDING);
        long activeItems = menuItemRepository.countByUserIdAndAvailableTrue(userId);
        long tablesCount = tableRepository.countByUserId(userId);

        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();
        List<Order> orders = orderRepository.findByUserId(userId);

        BigDecimal totalSales = BigDecimal.ZERO;
        BigDecimal todaySales = BigDecimal.ZERO;
        for (Order order : orders) {
            if (order.getStatus() == Order.OrderStatus.CANCELLED || order.getTotal() == null) {
                continue;
            }
            totalSales = totalSales.add(order.getTotal());
            if (order.getCreatedAt() != null && !order.getCreatedAt().isBefore(startOfToday)) {
                todaySales = todaySales.add(order.getTotal());
            }
        }

        Map<String, Object> stats = new HashMap<>();
        stats.put("totalOrders", totalOrders);
        stats.put("totalSales", totalSales.doubleValue());
        stats.put("todaySales", todaySales.doubleValue());
        stats.put("pendingOrders", pendingOrders);
        stats.put("activeItems", activeItems);
        stats.put("tablesCount", tablesCount);

        return ResponseEntity.ok(stats);
    }

    /**
     * GET /api/dashboard/recent-orders
     * Returns recent orders (limit 10, newest first)
     */
    @GetMapping("/recent-orders")
    public ResponseEntity<List<Map<String, Object>>> getRecentOrders(
            @AuthenticationPrincipal UserDetailsImpl currentUser
    ) {
        String userId = currentUser.getId();
        List<Order> orders = orderRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);

        List<Map<String, Object>> recentOrders = new ArrayList<>(orders.size());
        for (Order order : orders) {
            Map<String, Object> orderData = new HashMap<>();
            orderData.put("id", order.getId());
            orderData.put("orderNumber", order.getOrderNumber() != null
                    ? order.getOrderNumber()
                    : "ORD-" + order.getId());
            orderData.put("tableNumber", order.getTableNumber());
            orderData.put("amount", order.getTotal());
            orderData.put("status", order.getStatus());
            orderData.put("createdAt", order.getCreatedAt());
            recentOrders.add(orderData);
        }

        return ResponseEntity.ok(recentOrders);
    }

    /**
     * GET /api/dashboard/top-items
     * Returns top selling menu items aggregated from non-cancelled orders
     */
    @GetMapping("/top-items")
    public ResponseEntity<List<Map<String, Object>>> getTopItems(
            @AuthenticationPrincipal UserDetailsImpl currentUser
    ) {
        String userId = currentUser.getId();
        List<Order> orders = orderRepository.findByUserId(userId);
        List<Map<String, Object>> aggregated = aggregateTopItems(orders);

        int limit = Math.min(aggregated.size(), 5);
        return ResponseEntity.ok(aggregated.subList(0, limit));
    }

    /**
     * GET /api/dashboard/reports
     * Returns sales reports with optional date range filtering
     */
    @GetMapping("/reports")
    public ResponseEntity<Map<String, Object>> getReports(
            @AuthenticationPrincipal UserDetailsImpl currentUser,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo
    ) {
        String userId = currentUser.getId();
        List<Order> orders;
        if (dateFrom != null || dateTo != null) {
            LocalDateTime start = dateFrom != null ? dateFrom.atStartOfDay() : LocalDateTime.of(2000, 1, 1, 0, 0);
            LocalDateTime end = dateTo != null ? dateTo.plusDays(1).atStartOfDay() : LocalDateTime.now().plusDays(1);
            orders = orderRepository.findByUserIdAndCreatedAtBetween(userId, start, end);
        } else {
            orders = orderRepository.findByUserId(userId);
        }

        BigDecimal totalRevenue = BigDecimal.ZERO;
        Map<String, Long> ordersByStatus = new LinkedHashMap<>();
        for (Order.OrderStatus status : Order.OrderStatus.values()) {
            ordersByStatus.put(status.name().toLowerCase(Locale.ROOT), 0L);
        }

        for (Order order : orders) {
            if (order.getStatus() != null) {
                String statusKey = order.getStatus().name().toLowerCase(Locale.ROOT);
                ordersByStatus.merge(statusKey, 1L, Long::sum);
            }
            if (order.getStatus() != Order.OrderStatus.CANCELLED && order.getTotal() != null) {
                totalRevenue = totalRevenue.add(order.getTotal());
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("totalRevenue", totalRevenue.doubleValue());
        report.put("totalOrders", orders.size());
        report.put("ordersByStatus", ordersByStatus);
        report.put("topItems", aggregateTopItems(orders));

        return ResponseEntity.ok(report);
    }

    /**
     * GET /api/dashboard/recent-feedback
     * Returns recent customer feedback (limit 5)
     */
    @GetMapping("/recent-feedback")
    public ResponseEntity<List<Map<String, Object>>> getRecentFeedback(
            @AuthenticationPrincipal UserDetailsImpl currentUser
    ) {
        String userId = currentUser.getId();
        List<Feedback> feedbackList = feedbackRepository.findTop5ByUserIdOrderByCreatedAtDesc(userId);

        List<Map<String, Object>> recentFeedback = new ArrayList<>();
        for (Feedback feedback : feedbackList) {
            Map<String, Object> feedbackData = new HashMap<>();
            feedbackData.put("id", feedback.getId());
            feedbackData.put("orderNumber", feedback.getOrderNumber());
            feedbackData.put("tableNumber", feedback.getTableNumber());
            feedbackData.put("rating", feedback.getRating());
            feedbackData.put("comments", feedback.getComments());
            feedbackData.put("totalAmount", feedback.getTotalAmount());
            feedbackData.put("createdAt", feedback.getCreatedAt());
            recentFeedback.add(feedbackData);
        }

        return ResponseEntity.ok(recentFeedback);
    }

    private List<Map<String, Object>> aggregateTopItems(List<Order> orders) {
        Map<String, ItemAggregation> itemMap = new HashMap<>();

        for (Order order : orders) {
            if (order.getStatus() == Order.OrderStatus.CANCELLED || order.getItems() == null) {
                continue;
            }
            for (Order.OrderItem item : order.getItems()) {
                String name = item.getMenuItemName() != null ? item.getMenuItemName() : "Item #" + item.getMenuItemId();
                int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                double lineTotal = item.getPrice() != null ? item.getPrice().doubleValue() * qty : 0.0;

                itemMap.compute(name, (k, existing) -> {
                    if (existing == null) {
                        return new ItemAggregation(name, qty, lineTotal);
                    }
                    existing.totalSold += qty;
                    existing.totalRevenue += lineTotal;
                    return existing;
                });
            }
        }

        return itemMap.values().stream()
                .sorted(Comparator.comparingInt((ItemAggregation a) -> a.totalSold).reversed())
                .map(a -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("name", a.name);
                    map.put("totalSold", a.totalSold);
                    map.put("total_quantity", a.totalSold);
                    map.put("totalRevenue", a.totalRevenue);
                    map.put("total_revenue", a.totalRevenue);
                    return map;
                })
                .toList();
    }

    private static class ItemAggregation {
        final String name;
        int totalSold;
        double totalRevenue;

        ItemAggregation(String name, int totalSold, double totalRevenue) {
            this.name = name;
            this.totalSold = totalSold;
            this.totalRevenue = totalRevenue;
        }
    }
}
