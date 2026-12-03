package com.smartmenu.controller;

import com.smartmenu.dto.MessageResponse;
import com.smartmenu.dto.admin.PlatformGrowthResponse;
import com.smartmenu.dto.admin.PlatformOverviewResponse;
import com.smartmenu.dto.admin.TenantAnalyticsDto;
import com.smartmenu.service.PlatformAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Platform Owner Analytics & Tenant Management Controller.
 * Consumed by TechWareAfrica Admin app (techwareafricaadimn) via
 * either ADMIN JWT Bearer token or X-Admin-Api-Key header.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Platform Admin Analytics", description = "Platform owner KPIs, growth time-series, and tenant management")
@SecurityRequirement(name = "BearerAuth")
@SecurityRequirement(name = "AdminApiKey")
public class PlatformAdminController {

    private final PlatformAnalyticsService analyticsService;

    @GetMapping("/analytics/overview")
    @Operation(summary = "Get platform-wide overview KPIs across all restaurants")
    public ResponseEntity<PlatformOverviewResponse> getOverview() {
        return ResponseEntity.ok(analyticsService.getOverview());
    }

    @GetMapping("/analytics/growth")
    @Operation(summary = "Get time-series growth analytics (restaurants, orders, revenue)")
    public ResponseEntity<PlatformGrowthResponse> getGrowthAnalytics(
            @RequestParam(defaultValue = "month") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate
    ) {
        return ResponseEntity.ok(analyticsService.getGrowthAnalytics(period, fromDate, toDate));
    }

    @GetMapping("/analytics/orders-by-status")
    @Operation(summary = "Get platform-wide order counts grouped by status")
    public ResponseEntity<Map<String, Long>> getOrdersByStatus() {
        return ResponseEntity.ok(analyticsService.getOrdersByStatus());
    }

    @GetMapping("/analytics/restaurants")
    @Operation(summary = "Get per-restaurant performance and activity breakdown")
    public ResponseEntity<List<TenantAnalyticsDto>> getRestaurantsAnalytics(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active
    ) {
        return ResponseEntity.ok(analyticsService.getRestaurantAnalytics(search, active));
    }

    @PatchMapping("/tenants/{id}/status")
    @Operation(summary = "Activate or suspend a restaurant tenant")
    public ResponseEntity<?> updateTenantStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body
    ) {
        Boolean active = body.get("active");
        if (active == null) {
            return ResponseEntity.badRequest().body(new MessageResponse("Field 'active' (boolean) is required"));
        }
        try {
            return ResponseEntity.ok(analyticsService.updateTenantStatus(id, active));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new MessageResponse(ex.getMessage()));
        }
    }
}
