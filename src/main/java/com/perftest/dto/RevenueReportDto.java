package com.perftest.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Data
@NoArgsConstructor
public class RevenueReportDto {
    private String category;
    private Long orderCount;
    private Long itemCount;
    private BigDecimal totalRevenue;
    private BigDecimal averageOrderValue;
    
    // Constructor for JPQL with Double for AVG
    public RevenueReportDto(String category, Long orderCount, Long itemCount, BigDecimal totalRevenue, Double avgOrderValue) {
        this.category = category;
        this.orderCount = orderCount;
        this.itemCount = itemCount;
        this.totalRevenue = totalRevenue;
        this.averageOrderValue = avgOrderValue != null ? BigDecimal.valueOf(avgOrderValue) : BigDecimal.ZERO;
    }
    
    // Constructor for database queries with BigDecimal
    public RevenueReportDto(String category, Long orderCount, Long itemCount, BigDecimal totalRevenue, BigDecimal averageOrderValue) {
        this.category = category;
        this.orderCount = orderCount;
        this.itemCount = itemCount;
        this.totalRevenue = totalRevenue;
        this.averageOrderValue = averageOrderValue != null ? averageOrderValue : BigDecimal.ZERO;
    }
}

