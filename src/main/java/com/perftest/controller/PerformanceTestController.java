package com.perftest.controller;

import com.perftest.dto.ComparisonResult;
import com.perftest.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/performance")
@RequiredArgsConstructor
@Tag(name = "Performance Tests", description = "JPA vs JDBC performance comparison scenarios")
public class PerformanceTestController {
    
    private final Scenario1BulkInsertService scenario1Service;
    private final Scenario2NPlusOneService scenario2Service;
    private final Scenario3BulkUpdateService scenario3Service;
    private final Scenario4SingleCrudService scenario4Service;
    private final Scenario5BulkDeleteService scenario5Service;
    private final Scenario6ComplexQueryService scenario6Service;
    
    @GetMapping("/")
    public String home() {
        return """
            <html>
            <head><title>JPA vs JDBC Performance Testing</title></head>
            <body style="font-family: Arial, sans-serif; margin: 40px;">
                <h1>🚀 JPA vs JDBC Performance Testing Suite</h1>
                <p><strong>Interactive API:</strong> <a href="/swagger-ui.html">Swagger UI Documentation</a></p>
                
                <h2>📊 Available Test Scenarios</h2>
                
                <h3>Scenario 1: Bulk Insert (JDBC wins 5-8x)</h3>
                <p>POST /api/performance/scenario1/bulk-insert?recordCount=10000</p>
                <p>Tests: JPA saveAll vs JDBC Batch Insert</p>
                
                <h3>Scenario 2: N+1 Query Problem (Optimization matters)</h3>
                <p>POST /api/performance/scenario2/n-plus-one?orderCount=100&itemsPerOrder=10</p>
                <p>Tests: Naive JPA vs JOIN FETCH vs JDBC</p>
                
                <h3>Scenario 3: Bulk Update (JDBC wins 3-7x)</h3>
                <p>POST /api/performance/scenario3/bulk-update?recordCount=25000</p>
                <p>Tests: JPA (load+save) vs JPA Batch vs JDBC vs JDBC Batch</p>
                
                <h3>Scenario 4: Single CRUD Operations (JPA wins with cache!)</h3>
                <p>POST /api/performance/scenario4/single-crud?operationCount=1000</p>
                <p>Tests: JPA with First-Level Cache vs JDBC</p>
                
                <h3>Scenario 5: Bulk Delete with Cascades (JDBC CASCADE wins 10x+)</h3>
                <p>POST /api/performance/scenario5/bulk-delete?orderCount=2000&itemsPerOrder=10</p>
                <p>Tests: JPA Load+Delete vs JPA Query vs JDBC Manual vs JDBC CASCADE</p>
                
                <h3>Scenario 6: Complex Aggregation Query (JDBC wins 5-15x)</h3>
                <p>POST /api/performance/scenario6/complex-query?productCount=5000&orderCount=2000&itemsPerOrder=8</p>
                <p>Tests: JPA Load+Calculate vs JPQL vs Native SQL vs Pure JDBC</p>
                
                <hr>
                <p><strong>Cleanup:</strong> POST /api/performance/cleanup</p>
            </body>
            </html>
            """;
    }
    
    @PostMapping("/scenario1/bulk-insert")
    @Operation(summary = "Scenario 1: Bulk Insert Performance", 
               description = "Compares JPA saveAll vs JDBC batch insert. JDBC should be 5-10x faster for 10k+ records.")
    public ComparisonResult testBulkInsert(
            @RequestParam(defaultValue = "10000") int recordCount) {
        return scenario1Service.runBulkInsertComparison(recordCount);
    }
    
    @PostMapping("/scenario2/n-plus-one")
    @Operation(summary = "Scenario 2: N+1 Query Problem", 
               description = "Demonstrates N+1 problem with naive JPA loading vs optimized approaches")
    public ComparisonResult testNPlusOne(
            @RequestParam(defaultValue = "100") int orderCount,
            @RequestParam(defaultValue = "10") int itemsPerOrder) {
        return scenario2Service.runNPlusOneComparison(orderCount, itemsPerOrder);
    }
    
    @PostMapping("/scenario3/bulk-update")
    @Operation(summary = "Scenario 3: Bulk Update Performance", 
               description = "Tests 4 approaches: JPA naive, JPA batch, JDBC naive, JDBC batch. Shows entity loading overhead.")
    public ComparisonResult testBulkUpdate(
            @RequestParam(defaultValue = "25000") int recordCount) {
        return scenario3Service.runBulkUpdateComparison(recordCount);
    }
    
    @PostMapping("/scenario4/single-crud")
    @Operation(summary = "Scenario 4: Single Record CRUD Operations", 
               description = "JPA's first-level cache shines here! Individual operations where JPA can win.")
    public ComparisonResult testSingleCrud(
            @RequestParam(defaultValue = "1000") int operationCount) {
        return scenario4Service.runSingleCrudComparison(operationCount);
    }
    
    @PostMapping("/scenario5/bulk-delete")
    @Operation(summary = "Scenario 5: Bulk Delete with Cascades", 
               description = "Compares cascade delete strategies. Database CASCADE is most efficient.")
    public ComparisonResult testBulkDelete(
            @RequestParam(defaultValue = "2000") int orderCount,
            @RequestParam(defaultValue = "10") int itemsPerOrder) {
        return scenario5Service.runBulkDeleteComparison(orderCount, itemsPerOrder);
    }
    
    @PostMapping("/scenario6/complex-query")
    @Operation(summary = "Scenario 6: Complex Aggregation Query", 
               description = "Revenue report with JOINs and GROUP BY. Tests JPA entity loading vs SQL aggregation.")
    public ComparisonResult testComplexQuery(
            @RequestParam(defaultValue = "5000") int productCount,
            @RequestParam(defaultValue = "2000") int orderCount,
            @RequestParam(defaultValue = "8") int itemsPerOrder) {
        return scenario6Service.runComplexQueryComparison(productCount, orderCount, itemsPerOrder);
    }
    
    @PostMapping("/cleanup")
    @Operation(summary = "Cleanup Test Data", description = "Removes all test data from database")
    public String cleanup() {
        scenario1Service.cleanupProducts();
        scenario2Service.cleanupOrders();
        return "Test data cleaned up successfully";
    }
}

