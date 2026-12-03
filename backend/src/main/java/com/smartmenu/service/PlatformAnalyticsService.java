package com.smartmenu.service;

import com.smartmenu.dto.admin.AnalyticsDataPointDto;
import com.smartmenu.dto.admin.PlatformGrowthResponse;
import com.smartmenu.dto.admin.PlatformOverviewResponse;
import com.smartmenu.dto.admin.TenantAnalyticsDto;
import com.smartmenu.model.Order;
import com.smartmenu.model.User;
import com.smartmenu.model.UserRole;
import com.smartmenu.repository.FeedbackRepository;
import com.smartmenu.repository.MenuItemRepository;
import com.smartmenu.repository.OrderRepository;
import com.smartmenu.repository.TableRepository;
import com.smartmenu.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PlatformAnalyticsService {

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final MenuItemRepository menuItemRepository;
    private final TableRepository tableRepository;
    private final FeedbackRepository feedbackRepository;

    @Transactional(readOnly = true)
    public PlatformOverviewResponse getOverview() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfCurrentMonth = now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime startOfPreviousMonth = startOfCurrentMonth.minusMonths(1);

        long totalRestaurants = userRepository.countByRole(UserRole.RESTAURANT_OWNER);
        long activeRestaurants = userRepository.countByRoleAndActiveTrue(UserRole.RESTAURANT_OWNER);
        long newRestaurantsThisMonth = userRepository.countByRoleAndCreatedAtAfter(UserRole.RESTAURANT_OWNER, startOfCurrentMonth);

        long totalOrders = orderRepository.count();
        long completedOrders = orderRepository.countByStatus(Order.OrderStatus.COMPLETED);
        long pendingOrders = orderRepository.countByStatus(Order.OrderStatus.PENDING);
        long cancelledOrders = orderRepository.countByStatus(Order.OrderStatus.CANCELLED);

        BigDecimal totalOrderVolume = safeAmount(orderRepository.sumTotalRevenueExcludingCancelled());
        BigDecimal currentMonthVolume = safeAmount(orderRepository.sumRevenueBetween(startOfCurrentMonth, now));
        BigDecimal previousMonthVolume = safeAmount(orderRepository.sumRevenueBetween(startOfPreviousMonth, startOfCurrentMonth));
        double revenueGrowthPercent = calculateGrowthPercent(
                previousMonthVolume.doubleValue(),
                currentMonthVolume.doubleValue()
        );

        Double avgRating = feedbackRepository.getAverageRatingPlatformWide();
        double roundedRating = avgRating == null ? 0.0 : round2(avgRating);

        return PlatformOverviewResponse.builder()
                .totalRestaurants(totalRestaurants)
                .activeRestaurants(activeRestaurants)
                .newRestaurantsThisMonth(newRestaurantsThisMonth)
                .totalUsers(userRepository.count())
                .totalOrders(totalOrders)
                .completedOrders(completedOrders)
                .pendingOrders(pendingOrders)
                .cancelledOrders(cancelledOrders)
                .totalOrderVolume(totalOrderVolume)
                .currentMonthOrderVolume(currentMonthVolume)
                .previousMonthOrderVolume(previousMonthVolume)
                .revenueGrowthPercent(revenueGrowthPercent)
                .totalMenuItems(menuItemRepository.count())
                .activeMenuItems(menuItemRepository.countByAvailableTrue())
                .totalTables(tableRepository.count())
                .activeTables(tableRepository.countByActiveTrue())
                .totalFeedback(feedbackRepository.count())
                .averageRating(roundedRating)
                .generatedAt(now)
                .build();
    }

    @Transactional(readOnly = true)
    public PlatformGrowthResponse getGrowthAnalytics(String period, LocalDateTime fromDate, LocalDateTime toDate) {
        String normalizedPeriod = normalizePeriod(period);
        LocalDateTime end = toDate != null ? toDate : LocalDateTime.now();
        LocalDateTime start = fromDate != null ? fromDate : defaultStartForPeriod(normalizedPeriod, end);

        List<User> restaurants = userRepository.findByRoleAndCreatedAtBetweenOrderByCreatedAtAsc(
                UserRole.RESTAURANT_OWNER, start, end);
        List<Order> orders = orderRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(start, end);

        List<LocalDateTime> buckets = buildBuckets(start, end, normalizedPeriod);

        Map<String, Double> restaurantCounts = initBucketMap(buckets, normalizedPeriod);
        Map<String, Double> orderCounts = initBucketMap(buckets, normalizedPeriod);
        Map<String, Double> revenueTotals = initBucketMap(buckets, normalizedPeriod);

        for (User restaurant : restaurants) {
            if (restaurant.getCreatedAt() == null) continue;
            String key = bucketKey(restaurant.getCreatedAt(), normalizedPeriod);
            restaurantCounts.computeIfPresent(key, (k, v) -> v + 1.0);
        }

        for (Order order : orders) {
            if (order.getCreatedAt() == null) continue;
            String key = bucketKey(order.getCreatedAt(), normalizedPeriod);
            orderCounts.computeIfPresent(key, (k, v) -> v + 1.0);
            if (order.getStatus() != Order.OrderStatus.CANCELLED && order.getTotal() != null) {
                revenueTotals.computeIfPresent(key, (k, v) -> v + order.getTotal().doubleValue());
            }
        }

        List<AnalyticsDataPointDto> restaurantSeries = toDataPoints(buckets, restaurantCounts, normalizedPeriod);
        List<AnalyticsDataPointDto> orderSeries = toDataPoints(buckets, orderCounts, normalizedPeriod);
        List<AnalyticsDataPointDto> revenueSeries = toDataPoints(buckets, revenueTotals, normalizedPeriod);

        return PlatformGrowthResponse.builder()
                .period(normalizedPeriod)
                .fromDate(start)
                .toDate(end)
                .restaurants(restaurantSeries)
                .orders(orderSeries)
                .revenue(revenueSeries)
                .restaurantsGrowthPercent(seriesGrowth(restaurantSeries))
                .ordersGrowthPercent(seriesGrowth(orderSeries))
                .revenueGrowthPercent(seriesGrowth(revenueSeries))
                .build();
    }

    @Transactional(readOnly = true)
    public List<TenantAnalyticsDto> getRestaurantAnalytics(String search, Boolean active) {
        List<User> restaurants = userRepository.findByRoleOrderByCreatedAtDesc(UserRole.RESTAURANT_OWNER);

        Map<String, OrderStats> orderStatsMap = new HashMap<>();
        for (Object[] row : orderRepository.getOrderStatsByUser()) {
            String userId = String.valueOf(row[0]);
            long total = ((Number) row[1]).longValue();
            BigDecimal revenue = row[2] instanceof BigDecimal bd ? bd : BigDecimal.valueOf(((Number) row[2]).doubleValue());
            long completed = ((Number) row[3]).longValue();
            LocalDateTime lastOrderAt = (LocalDateTime) row[4];
            orderStatsMap.put(userId, new OrderStats(total, completed, revenue, lastOrderAt));
        }

        Map<String, Long> menuCounts = toCountMap(menuItemRepository.countMenuItemsByUser());
        Map<String, Long> tableCounts = toCountMap(tableRepository.countTablesByUser());

        Map<String, FeedbackStats> feedbackStatsMap = new HashMap<>();
        for (Object[] row : feedbackRepository.getFeedbackStatsByUser()) {
            String userId = String.valueOf(row[0]);
            long count = ((Number) row[1]).longValue();
            double avg = ((Number) row[2]).doubleValue();
            feedbackStatsMap.put(userId, new FeedbackStats(count, round2(avg)));
        }

        String normalizedSearch = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<TenantAnalyticsDto> results = new ArrayList<>();

        for (User user : restaurants) {
            if (active != null && user.isActive() != active) {
                continue;
            }
            if (!normalizedSearch.isEmpty() && !matchesSearch(user, normalizedSearch)) {
                continue;
            }

            String uid = String.valueOf(user.getId());
            OrderStats oStats = orderStatsMap.getOrDefault(uid, OrderStats.EMPTY);
            FeedbackStats fStats = feedbackStatsMap.getOrDefault(uid, FeedbackStats.EMPTY);

            results.add(TenantAnalyticsDto.builder()
                    .id(user.getId())
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .restaurantName(user.getRestaurantName())
                    .firstName(user.getFirstName())
                    .lastName(user.getLastName())
                    .phone(user.getPhone())
                    .active(user.isActive())
                    .createdAt(user.getCreatedAt())
                    .totalOrders(oStats.totalOrders)
                    .completedOrders(oStats.completedOrders)
                    .totalRevenue(oStats.totalRevenue)
                    .menuItemsCount(menuCounts.getOrDefault(uid, 0L))
                    .tablesCount(tableCounts.getOrDefault(uid, 0L))
                    .feedbackCount(fStats.count)
                    .averageRating(fStats.averageRating)
                    .lastOrderAt(oStats.lastOrderAt)
                    .build());
        }

        return results;
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getOrdersByStatus() {
        Map<String, Long> breakdown = new LinkedHashMap<>();
        for (Order.OrderStatus status : Order.OrderStatus.values()) {
            breakdown.put(status.name(), 0L);
        }
        for (Object[] row : orderRepository.countOrdersGroupedByStatus()) {
            Order.OrderStatus status = (Order.OrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            if (status != null) {
                breakdown.put(status.name(), count);
            }
        }
        return breakdown;
    }

    @Transactional
    public TenantAnalyticsDto updateTenantStatus(Long tenantId, boolean active) {
        User user = userRepository.findById(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + tenantId));
        if (user.getRole() != UserRole.RESTAURANT_OWNER) {
            throw new IllegalArgumentException("User is not a restaurant tenant: " + tenantId);
        }
        user.setActive(active);
        userRepository.save(user);

        return getRestaurantAnalytics(null, null).stream()
                .filter(t -> Objects.equals(t.getId(), tenantId))
                .findFirst()
                .orElseThrow();
    }

    private boolean matchesSearch(User user, String search) {
        return containsIgnoreCase(user.getRestaurantName(), search)
                || containsIgnoreCase(user.getUsername(), search)
                || containsIgnoreCase(user.getEmail(), search)
                || containsIgnoreCase(user.getFirstName(), search)
                || containsIgnoreCase(user.getLastName(), search);
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private Map<String, Long> toCountMap(List<Object[]> rows) {
        Map<String, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }
        return map;
    }

    private BigDecimal safeAmount(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private double calculateGrowthPercent(double previous, double current) {
        if (previous <= 0.0) {
            return current > 0.0 ? 100.0 : 0.0;
        }
        return round2(((current - previous) / previous) * 100.0);
    }

    private double seriesGrowth(List<AnalyticsDataPointDto> series) {
        if (series.size() < 2) {
            return 0.0;
        }
        double previous = series.get(series.size() - 2).getValue();
        double current = series.get(series.size() - 1).getValue();
        return calculateGrowthPercent(previous, current);
    }

    private String normalizePeriod(String period) {
        if (period == null) return "month";
        return switch (period.trim().toLowerCase(Locale.ROOT)) {
            case "day", "week", "month", "year" -> period.trim().toLowerCase(Locale.ROOT);
            default -> "month";
        };
    }

    private LocalDateTime defaultStartForPeriod(String period, LocalDateTime end) {
        return switch (period) {
            case "day" -> end.minusDays(30).withHour(0).withMinute(0).withSecond(0).withNano(0);
            case "week" -> end.minusWeeks(12).withHour(0).withMinute(0).withSecond(0).withNano(0);
            case "year" -> end.minusYears(3).withDayOfYear(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
            default -> end.minusMonths(5).withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        };
    }

    private List<LocalDateTime> buildBuckets(LocalDateTime start, LocalDateTime end, String period) {
        List<LocalDateTime> buckets = new ArrayList<>();
        LocalDateTime cursor = alignToBucketStart(start, period);
        LocalDateTime endAligned = alignToBucketStart(end, period);

        while (!cursor.isAfter(endAligned)) {
            buckets.add(cursor);
            cursor = switch (period) {
                case "day" -> cursor.plusDays(1);
                case "week" -> cursor.plusWeeks(1);
                case "year" -> cursor.plusYears(1);
                default -> cursor.plusMonths(1);
            };
        }
        return buckets;
    }

    private LocalDateTime alignToBucketStart(LocalDateTime dt, String period) {
        return switch (period) {
            case "day" -> dt.withHour(0).withMinute(0).withSecond(0).withNano(0);
            case "week" -> dt.toLocalDate().with(WeekFields.ISO.dayOfWeek(), 1).atStartOfDay();
            case "year" -> dt.withDayOfYear(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
            default -> dt.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        };
    }

    private Map<String, Double> initBucketMap(List<LocalDateTime> buckets, String period) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (LocalDateTime bucket : buckets) {
            map.put(bucketKey(bucket, period), 0.0);
        }
        return map;
    }

    private String bucketKey(LocalDateTime dt, String period) {
        LocalDate date = dt.toLocalDate();
        return switch (period) {
            case "day" -> date.format(DateTimeFormatter.ISO_LOCAL_DATE);
            case "week" -> {
                LocalDate weekStart = date.with(WeekFields.ISO.dayOfWeek(), 1);
                yield weekStart.format(DateTimeFormatter.ISO_LOCAL_DATE);
            }
            case "year" -> String.valueOf(date.getYear());
            default -> String.format("%d-%02d", date.getYear(), date.getMonthValue());
        };
    }

    private String bucketLabel(LocalDateTime dt, String period) {
        return switch (period) {
            case "day" -> dt.format(DateTimeFormatter.ofPattern("MMM dd"));
            case "week" -> "Wk " + dt.format(DateTimeFormatter.ofPattern("MMM dd"));
            case "year" -> String.valueOf(dt.getYear());
            default -> dt.format(DateTimeFormatter.ofPattern("MMM yyyy"));
        };
    }

    private List<AnalyticsDataPointDto> toDataPoints(
            List<LocalDateTime> buckets,
            Map<String, Double> values,
            String period
    ) {
        List<AnalyticsDataPointDto> points = new ArrayList<>(buckets.size());
        for (LocalDateTime bucket : buckets) {
            String key = bucketKey(bucket, period);
            double value = round2(values.getOrDefault(key, 0.0));
            points.add(new AnalyticsDataPointDto(bucket, value, bucketLabel(bucket, period)));
        }
        return points;
    }

    private record OrderStats(long totalOrders, long completedOrders, BigDecimal totalRevenue, LocalDateTime lastOrderAt) {
        static final OrderStats EMPTY = new OrderStats(0L, 0L, BigDecimal.ZERO, null);
    }

    private record FeedbackStats(long count, double averageRating) {
        static final FeedbackStats EMPTY = new FeedbackStats(0L, 0.0);
    }
}
