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
public class TenantAnalyticsDto {
    private Long id;
    private String username;
    private String email;
    private String restaurantName;
    private String firstName;
    private String lastName;
    private String phone;
    private boolean active;
    private LocalDateTime createdAt;
    private long totalOrders;
    private long completedOrders;
    private BigDecimal totalRevenue;
    private long menuItemsCount;
    private long tablesCount;
    private long feedbackCount;
    private double averageRating;
    private LocalDateTime lastOrderAt;
}
