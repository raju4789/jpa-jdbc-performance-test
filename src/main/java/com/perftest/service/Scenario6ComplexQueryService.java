package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.dto.RevenueReportDto;
import com.perftest.entity.Order;
import com.perftest.entity.OrderItem;
import com.perftest.entity.Product;
import com.perftest.repository.jpa.OrderRepository;
import com.perftest.repository.jpa.ProductRepository;
import com.perftest.util.QueryCounter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario6ComplexQueryService {
    
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;
    private final QueryCounter queryCounter;
    private final Scenario1BulkInsertService scenario1Service;
    private final Scenario2NPlusOneService scenario2Service;
    
    public ComparisonResult runComplexQueryComparison(int productCount, int orderCount, int itemsPerOrder) {
        log.info("Starting Complex Query Scenario - Products: {}, Orders: {}", productCount, orderCount);
        
        // Setup test data
        setupTestData(productCount, orderCount, itemsPerOrder);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Test 1: JPA - Load entities and calculate in Java (slowest)
        results.add(testJpaNaiveAggregation());
        
        // Test 2: JPA - Using JPQL aggregation (better)
        results.add(testJpqlAggregation());
        
        // Test 3: JPA - Native SQL query (good)
        results.add(testJpaNativeQuery());
        
        // Test 4: JDBC - Direct SQL (fastest)
        results.add(testJdbcAggregation());
        
        // Calculate comparison
        PerformanceResult jpaNaive = results.get(0);
        PerformanceResult jdbc = results.get(3);
        double speedup = (double) jpaNaive.getTimeMs() / jdbc.getTimeMs();
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 6: Complex Query & Aggregation");
        comparison.setScenarioDescription(
            "Generate revenue report by category (JOIN 3 tables, GROUP BY, aggregate functions)"
        );
        comparison.setResults(results);
        comparison.setWinner("JDBC / Native SQL");
        comparison.setSpeedupDescription(
            String.format("Pure JDBC is %.2fx faster than loading entities", speedup)
        );
        comparison.setExplanation(
            "For reporting and aggregations: 1) Loading entities wastes memory - you don't need them. " +
            "2) Database aggregations are optimized (indexes, query planner). " +
            "3) Calculating in Java after loading is inefficient. " +
            "Use JPQL aggregation or native SQL for reports."
        );
        
        log.info("Complex Query Results - JPA Naive: {}ms, JPQL: {}ms, Native: {}ms, JDBC: {}ms", 
            results.get(0).getTimeMs(), results.get(1).getTimeMs(), 
            results.get(2).getTimeMs(), results.get(3).getTimeMs());
        
        // Cleanup
        cleanup();
        
        return comparison;
    }
    
    @Transactional
    public PerformanceResult testJpaNaiveAggregation() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Load ALL products (memory intensive!)
        List<Product> products = productRepository.findAll();
        Map<Long, Product> productMap = products.stream()
            .collect(Collectors.toMap(Product::getId, p -> p));
        
        // Load ALL orders with items (N+1 if not careful)
        List<Order> orders = orderRepository.findAllWithItems();
        
        // Calculate in Java - inefficient
        Map<String, RevenueReportDto> reportMap = new HashMap<>();
        
        for (Order order : orders) {
            for (OrderItem item : order.getItems()) {
                Product product = productMap.get(item.getProductId());
                if (product != null) {
                    String category = product.getCategory();
                    
                    RevenueReportDto report = reportMap.computeIfAbsent(category, 
                        k -> new RevenueReportDto(k, 0L, 0L, BigDecimal.ZERO, BigDecimal.ZERO));
                    
                    report.setItemCount(report.getItemCount() + 1);
                    report.setTotalRevenue(report.getTotalRevenue().add(item.getSubtotal()));
                }
            }
        }
        
        // Calculate order counts and averages
        for (Order order : orders) {
            Set<String> categories = order.getItems().stream()
                .map(item -> productMap.get(item.getProductId()))
                .filter(Objects::nonNull)
                .map(Product::getCategory)
                .collect(Collectors.toSet());
            
            for (String category : categories) {
                RevenueReportDto report = reportMap.get(category);
                if (report != null) {
                    report.setOrderCount(report.getOrderCount() + 1);
                }
            }
        }
        
        // Calculate averages
        for (RevenueReportDto report : reportMap.values()) {
            if (report.getOrderCount() > 0) {
                report.setAverageOrderValue(
                    report.getTotalRevenue().divide(
                        BigDecimal.valueOf(report.getOrderCount()), 2, RoundingMode.HALF_UP
                    )
                );
            }
        }
        
        List<RevenueReportDto> results = new ArrayList<>(reportMap.values());
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Naive Aggregation: {}ms, {} queries, {} categories", duration, queries, results.size());
        return new PerformanceResult("JPA Load All & Calculate in Java", duration, queries, results.size());
    }
    
    @Transactional
    public PerformanceResult testJpqlAggregation() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // JPQL with JOIN and aggregation - better but still through ORM layer
        String jpql = """
            SELECT new com.perftest.dto.RevenueReportDto(
                p.category,
                COUNT(DISTINCT o.id),
                COUNT(oi.id),
                SUM(oi.subtotal),
                AVG(o.totalAmount)
            )
            FROM OrderItem oi
            JOIN oi.order o
            JOIN Product p ON p.id = oi.productId
            GROUP BY p.category
            ORDER BY SUM(oi.subtotal) DESC
            """;
        
        Query query = entityManager.createQuery(jpql, RevenueReportDto.class);
        @SuppressWarnings("unchecked")
        List<RevenueReportDto> results = (List<RevenueReportDto>) query.getResultList();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPQL Aggregation: {}ms, {} queries, {} categories", duration, queries, results.size());
        return new PerformanceResult("JPQL with Aggregation", duration, queries, results.size());
    }
    
    @Transactional
    public PerformanceResult testJpaNativeQuery() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Native SQL through JPA EntityManager
        String sql = """
            SELECT 
                p.category,
                COUNT(DISTINCT o.id) as order_count,
                COUNT(oi.id) as item_count,
                SUM(oi.subtotal) as total_revenue,
                AVG(o.total_amount) as avg_order_value
            FROM order_items oi
            JOIN orders o ON oi.order_id = o.id
            JOIN products p ON oi.product_id = p.id
            GROUP BY p.category
            ORDER BY total_revenue DESC
            """;
        
        Query query = entityManager.createNativeQuery(sql);
        @SuppressWarnings("unchecked")
        List<Object[]> rawResults = (List<Object[]>) query.getResultList();
        
        List<RevenueReportDto> results = rawResults.stream()
            .map(row -> {
                Object avgValue = row[4];
                BigDecimal avgOrderValue = null;
                if (avgValue instanceof Double) {
                    avgOrderValue = BigDecimal.valueOf((Double) avgValue);
                } else if (avgValue instanceof BigDecimal) {
                    avgOrderValue = (BigDecimal) avgValue;
                } else {
                    avgOrderValue = BigDecimal.ZERO;
                }
                
                return new RevenueReportDto(
                    (String) row[0],
                    ((Number) row[1]).longValue(),
                    ((Number) row[2]).longValue(),
                    (BigDecimal) row[3],
                    avgOrderValue
                );
            })
            .toList();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Native Query: {}ms, {} queries, {} categories", duration, queries, results.size());
        return new PerformanceResult("JPA Native SQL Query", duration, queries, results.size());
    }
    
    public PerformanceResult testJdbcAggregation() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Pure JDBC - most efficient for reporting
        String sql = """
            SELECT 
                p.category,
                COUNT(DISTINCT o.id) as order_count,
                COUNT(oi.id) as item_count,
                SUM(oi.subtotal) as total_revenue,
                AVG(o.total_amount) as avg_order_value
            FROM order_items oi
            JOIN orders o ON oi.order_id = o.id
            JOIN products p ON oi.product_id = p.id
            GROUP BY p.category
            ORDER BY total_revenue DESC
            """;
        
        List<RevenueReportDto> results = jdbcTemplate.query(sql, (rs, rowNum) -> 
            new RevenueReportDto(
                rs.getString("category"),
                rs.getLong("order_count"),
                rs.getLong("item_count"),
                rs.getBigDecimal("total_revenue"),
                rs.getBigDecimal("avg_order_value")
            )
        );
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Aggregation: {}ms, {} queries, {} categories", duration, queries, results.size());
        return new PerformanceResult("Pure JDBC with SQL Aggregation", duration, queries, results.size());
    }
    
    private void setupTestData(int productCount, int orderCount, int itemsPerOrder) {
        cleanup();
        scenario1Service.testJdbcBatchInsert(productCount);
        scenario2Service.setupTestData(orderCount, itemsPerOrder);
        log.info("Setup complete: {} products, {} orders", productCount, orderCount);
    }
    
    private void cleanup() {
        scenario2Service.cleanupOrders();
        scenario1Service.cleanupProducts();
    }
}

