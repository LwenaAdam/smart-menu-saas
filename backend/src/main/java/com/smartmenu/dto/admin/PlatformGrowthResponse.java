package com.smartmenu.dto.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformGrowthResponse {
    private String period;
    private LocalDateTime fromDate;
    private LocalDateTime toDate;
    private List<AnalyticsDataPointDto> restaurants;
    private List<AnalyticsDataPointDto> orders;
    private List<AnalyticsDataPointDto> revenue;
    private double restaurantsGrowthPercent;
    private double ordersGrowthPercent;
    private double revenueGrowthPercent;
}
