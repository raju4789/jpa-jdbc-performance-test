package com.perftest.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ComparisonResult {
    private String scenarioName;
    private String scenarioDescription;
    private List<PerformanceResult> results;
    private String winner;
    private String speedupDescription;
    private String explanation;
}

