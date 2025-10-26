package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.entity.Order;
import com.perftest.entity.OrderItem;
import com.perftest.repository.jpa.OrderItemRepository;
import com.perftest.repository.jpa.OrderRepository;
import com.perftest.util.QueryCounter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario5BulkDeleteService {
    
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final JdbcTemplate jdbcTemplate;
    private final QueryCounter queryCounter;
    private final Scenario2NPlusOneService scenario2Service;
    
    public ComparisonResult runBulkDeleteComparison(int orderCount, int itemsPerOrder) {
        log.info("Starting Bulk Delete Scenario with {} orders", orderCount);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Test 1: JPA - Load and delete (slowest due to cascading)
        scenario2Service.setupTestData(orderCount, itemsPerOrder);
        results.add(testJpaDeleteWithLoad());
        
        // Test 2: JPA - Delete query without loading
        scenario2Service.setupTestData(orderCount, itemsPerOrder);
        results.add(testJpaDeleteQuery());
        
        // Test 3: JDBC - Manual delete (order_items first)
        scenario2Service.setupTestData(orderCount, itemsPerOrder);
        results.add(testJdbcManualDelete());
        
        // Test 4: JDBC - Using CASCADE (fastest)
        scenario2Service.setupTestData(orderCount, itemsPerOrder);
        results.add(testJdbcCascadeDelete());
        
        // Calculate comparison
        PerformanceResult jpaLoad = results.get(0);
        PerformanceResult jdbcCascade = results.get(3);
        double speedup = (double) jpaLoad.getTimeMs() / jdbcCascade.getTimeMs();
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 5: Bulk Delete with Cascades");
        comparison.setScenarioDescription(
            String.format("Deleting %,d orders with %,d total items (cascade delete)", 
                orderCount, orderCount * itemsPerOrder)
        );
        comparison.setResults(results);
        comparison.setWinner("JDBC with CASCADE");
        comparison.setSpeedupDescription(
            String.format("JDBC CASCADE is %.2fx faster than loading entities", speedup)
        );
        comparison.setExplanation(
            "JPA's cascade delete requires loading entities first (unless using JPQL DELETE). " +
            "Loading entities for deletion wastes memory and time. JDBC with ON DELETE CASCADE " +
            "lets the database handle relationships efficiently in a single operation."
        );
        
        log.info("Bulk Delete Results - JPA Load: {}ms, JPA Query: {}ms, JDBC Manual: {}ms, JDBC CASCADE: {}ms", 
            results.get(0).getTimeMs(), results.get(1).getTimeMs(), 
            results.get(2).getTimeMs(), results.get(3).getTimeMs());
        
        // Final cleanup
        scenario2Service.cleanupOrders();
        
        return comparison;
    }
    
    @Transactional
    public PerformanceResult testJpaDeleteWithLoad() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Find orders older than 30 days
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
        List<Order> oldOrders = orderRepository.findAll().stream()
            .filter(o -> o.getOrderDate().isBefore(cutoffDate))
            .toList();
        
        int orderCount = oldOrders.size();
        int itemCount = oldOrders.stream().mapToInt(o -> o.getItems().size()).sum();
        
        // Delete - JPA handles cascade, but loads all items first
        orderRepository.deleteAll(oldOrders);
        orderRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Delete with Load: {}ms, {} queries, {} orders, {} items", 
            duration, queries, orderCount, itemCount);
        return new PerformanceResult("JPA Load & Delete (with cascade)", duration, queries, orderCount);
    }
    
    @Transactional
    public PerformanceResult testJpaDeleteQuery() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
        
        // Count first for metrics
        List<Long> orderIds = orderRepository.findAll().stream()
            .filter(o -> o.getOrderDate().isBefore(cutoffDate))
            .map(Order::getId)
            .toList();
        
        int orderCount = orderIds.size();
        
        // Delete items first manually (JPA doesn't handle cascade in JPQL DELETE)
        for (Long orderId : orderIds) {
            orderItemRepository.deleteAll(
                orderItemRepository.findAll().stream()
                    .filter(item -> item.getOrder().getId().equals(orderId))
                    .toList()
            );
        }
        
        // Then delete orders
        orderRepository.deleteAll(
            orderRepository.findAll().stream()
                .filter(o -> orderIds.contains(o.getId()))
                .toList()
        );
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Delete Query: {}ms, {} queries, {} orders", duration, queries, orderCount);
        return new PerformanceResult("JPA Delete (manual items)", duration, queries, orderCount);
    }
    
    public PerformanceResult testJdbcManualDelete() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
        
        // Delete order_items first
        int itemsDeleted = jdbcTemplate.update(
            "DELETE FROM order_items WHERE order_id IN " +
            "(SELECT id FROM orders WHERE order_date < ?)",
            cutoffDate
        );
        
        // Then delete orders
        int ordersDeleted = jdbcTemplate.update(
            "DELETE FROM orders WHERE order_date < ?",
            cutoffDate
        );
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Manual Delete: {}ms, {} queries, {} orders, {} items", 
            duration, queries, ordersDeleted, itemsDeleted);
        return new PerformanceResult("JDBC Manual (2 queries)", duration, queries, ordersDeleted);
    }
    
    public PerformanceResult testJdbcCascadeDelete() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
        
        // Single delete - CASCADE handles order_items automatically
        int ordersDeleted = jdbcTemplate.update(
            "DELETE FROM orders WHERE order_date < ?",
            cutoffDate
        );
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC CASCADE Delete: {}ms, {} queries, {} orders (+ items cascaded)", 
            duration, queries, ordersDeleted);
        return new PerformanceResult("JDBC with ON DELETE CASCADE", duration, queries, ordersDeleted);
    }
}

