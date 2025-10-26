package com.perftest.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceResult {
    private String approach;
    private long timeMs;
    private int queriesExecuted;
    private int recordsProcessed;
    private double recordsPerSecond;
    
    public PerformanceResult(String approach, long timeMs, int queriesExecuted, int recordsProcessed) {
        this.approach = approach;
        this.timeMs = timeMs;
        this.queriesExecuted = queriesExecuted;
        this.recordsProcessed = recordsProcessed;
        this.recordsPerSecond = recordsProcessed > 0 && timeMs > 0 ? 
            (recordsProcessed * 1000.0) / timeMs : 0;
    }
}

