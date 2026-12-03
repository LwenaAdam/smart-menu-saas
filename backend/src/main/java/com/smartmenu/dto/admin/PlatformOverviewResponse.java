package com.smartmenu.dto.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformOverviewResponse {
    private long totalRestaurants;
    private long activeRestaurants;
    private long newRestaurantsThisMonth;
    private long totalUsers;
    private long totalOrders;
    private long completedOrders;
    private long pendingOrders;
    private long cancelledOrders;
    private BigDecimal totalOrderVolume;
    private BigDecimal currentMonthOrderVolume;
    private BigDecimal previousMonthOrderVolume;
    private double revenueGrowthPercent;
    private long totalMenuItems;
    private long activeMenuItems;
    private long totalTables;
    private long activeTables;
    private long totalFeedback;
    private double averageRating;
    private LocalDateTime generatedAt;
}
