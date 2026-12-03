package com.smartmenu.dto.admin;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnalyticsDataPointDto {
    private LocalDateTime date;
    private double value;
    private String label;
}
