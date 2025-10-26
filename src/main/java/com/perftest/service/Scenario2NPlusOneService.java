package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.entity.Order;
import com.perftest.entity.OrderItem;
import com.perftest.entity.OrderStatus;
import com.perftest.repository.jdbc.OrderJdbcRepository;
import com.perftest.repository.jpa.OrderRepository;
import com.perftest.repository.jpa.OrderItemRepository;
import com.perftest.util.QueryCounter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * SCENARIO 2: N+1 QUERY PROBLEM
 * 
 * WHAT THIS TESTS:
 * ================
 * The infamous N+1 query problem that kills performance!
 * 
 * THE PROBLEM:
 * -----------
 * When you load orders, then try to access their items...
 * 
 * QUERY 1: SELECT * FROM orders;           (gets 100 orders)
 * QUERY 2: SELECT * FROM order_items WHERE order_id = 1;  (gets items for order 1)
 * QUERY 3: SELECT * FROM order_items WHERE order_id = 2;  (gets items for order 2)
 * QUERY 4: SELECT * FROM order_items WHERE order_id = 3;  (gets items for order 3)
 * ... (repeat 100 times!)
 * 
 * TOTAL: 101 queries for 100 orders with 10 items each!
 * 
 * WHY THIS IS BAD:
 * - Network overhead: 101 database round trips
 * - Database load: 101 separate queries
 * - SLOOOOW! ❌
 * 
 * THE SOLUTION:
 * ------------
 * Use JOIN FETCH to get everything in ONE query!
 * 
 * QUERY 1: SELECT o.*, i.* 
 *          FROM orders o 
 *          LEFT JOIN order_items i ON o.id = i.order_id;
 * 
 * TOTAL: 1 query! ✅
 * 
 * METHODS TESTED:
 * --------------
 * 1. JPA findAll() + access items      → N+1 problem (BAD!)
 * 2. JPA with JOIN FETCH                → 1 query (GOOD!)
 * 3. JDBC with separate queries         → N+1 problem (BAD!)
 * 4. JDBC with JOIN                     → 1 query (GOOD!)
 * 
 * LESSON:
 * -------
 * Always use JOIN FETCH for related collections in JPA!
 * Always use JOIN for related data in JDBC!
 * 
 * REAL-WORLD USE CASE:
 * -------------------
 * Loading user's orders with items on order history page
 * Loading products with their reviews on product page
 * Loading reports with related data
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario2NPlusOneService {
    
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderJdbcRepository orderJdbcRepository;
    private final QueryCounter queryCounter;
    private final Random random = new Random();
    
    public ComparisonResult runNPlusOneComparison(int orderCount, int itemsPerOrder) {
        log.info("Starting N+1 Problem Scenario with {} orders", orderCount);
        
        // Setup test data
        setupTestData(orderCount, itemsPerOrder);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Test 1: JPA Naive - N+1 problem (slowest)
        results.add(testNaiveJpaLoad());
        
        // Test 2: JPA with JOIN FETCH - solves N+1 (good)
        results.add(testJoinFetchLoad());
        
        // Test 3: JDBC Naive - multiple queries (slow)
        results.add(testJdbcNaiveLoad());
        
        // Test 4: JDBC Optimized - single JOIN query (fastest)
        results.add(testJdbcOptimizedLoad());
        
        // Calculate comparison
        PerformanceResult jpaNaive = results.get(0);
        PerformanceResult jpaOptimized = results.get(1);
        PerformanceResult jdbcNaive = results.get(2);
        PerformanceResult jdbcOptimized = results.get(3);
        
        double speedup = (double) jpaNaive.getTimeMs() / jdbcOptimized.getTimeMs();
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 2: N+1 Query Problem");
        comparison.setScenarioDescription(
            String.format("Loading %d orders with %d items each", orderCount, itemsPerOrder)
        );
        comparison.setResults(results);
        comparison.setWinner("JDBC Optimized / JPA JOIN FETCH");
        comparison.setSpeedupDescription(
            String.format("Optimized approaches are %.1fx faster than naive (%.1f queries reduced to 1)", 
                speedup, (double) jpaNaive.getQueriesExecuted())
        );
        comparison.setExplanation(
            String.format(
                "Classic N+1 problem: Naive approaches executed %d queries (1 + %d for items). " +
                "JPA JOIN FETCH and JDBC JOIN both solve this with a single query. " +
                "The key learning: ALWAYS eager load collections with JOIN/FETCH when you know you'll need them. " +
                "Lazy loading convenience can create massive performance issues.",
                jpaNaive.getQueriesExecuted(), orderCount
            )
        );
        
        log.info("N+1 Results - JPA Naive: {}ms ({}q), JPA FETCH: {}ms ({}q), JDBC Naive: {}ms ({}q), JDBC Opt: {}ms ({}q)",
            jpaNaive.getTimeMs(), jpaNaive.getQueriesExecuted(),
            jpaOptimized.getTimeMs(), jpaOptimized.getQueriesExecuted(),
            jdbcNaive.getTimeMs(), jdbcNaive.getQueriesExecuted(),
            jdbcOptimized.getTimeMs(), jdbcOptimized.getQueriesExecuted());
        
        // Cleanup
        cleanupOrders();
        
        return comparison;
    }
    
    /**
     * TEST 1: JPA Naive - THE N+1 PROBLEM! ❌
     * 
     * WHAT THIS DOES:
     * - Calls orderRepository.findAll() → Gets all orders
     * - Loops through orders
     * - For each order, calls order.getItems() → THIS TRIGGERS A QUERY!
     * 
     * EXAMPLE:
     * --------
     * QUERY 1: SELECT * FROM orders;          // Get 100 orders
     * Loop:
     *   QUERY 2: SELECT * FROM order_items WHERE order_id = 1;  // Items for order 1
     *   QUERY 3: SELECT * FROM order_items WHERE order_id = 2;  // Items for order 2
     *   ... (100 more queries!)
     * 
     * TOTAL: 101 queries! ❌❌❌
     * 
     * WHY THIS HAPPENS:
     * - JPA loads orders with LAZY associations
     * - When you access order.getItems(), JPA runs a separate query
     * - This is called "lazy loading"
     * 
     * THIS IS THE PROBLEM! DON'T DO THIS!
     */
    @Transactional
    public PerformanceResult testNaiveJpaLoad() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // BAD: This triggers lazy loading - N+1 problem!
        List<Order> orders = orderRepository.findAll();
        
        // Access items - this triggers a separate query for EACH order!
        int totalItems = 0;
        for (Order order : orders) {
            totalItems += order.getItems().size(); // N+1: One query per order!
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("Naive JPA (N+1): {}ms, {} queries, {} items loaded", duration, queries, totalItems);
        
        return new PerformanceResult("JPA Naive (N+1 Problem)", duration, queries, orders.size());
    }
    
    /**
     * TEST 2: JPA with JOIN FETCH - THE SOLUTION! ✅
     * 
     * WHAT THIS DOES:
     * - Uses a custom query with JOIN FETCH
     * - Loads orders AND their items in ONE query
     * - No lazy loading = No N+1 problem!
     * 
     * EXAMPLE:
     * --------
     * QUERY 1: SELECT o.*, i.* 
     *          FROM orders o 
     *          LEFT JOIN order_items i ON o.id = i.order_id;
     * 
     * TOTAL: 1 query! ✅✅✅
     * 
     * WHY THIS WORKS:
     * - JOIN FETCH tells JPA to load everything at once
     * - Everything comes back in one database call
     * - All items are already in memory
     * - No additional queries needed!
     * 
     * THIS IS THE CORRECT WAY! ✅
     */
    @Transactional
    public PerformanceResult testJoinFetchLoad() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // GOOD: JOIN FETCH loads everything in ONE query!
        List<Order> orders = orderRepository.findAllWithItems();
        
        // Items already loaded - no additional queries!
        int totalItems = 0;
        for (Order order : orders) {
            totalItems += order.getItems().size(); // Already in memory!
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA JOIN FETCH: {}ms, {} queries, {} items loaded", duration, queries, totalItems);
        
        return new PerformanceResult("JPA with JOIN FETCH", duration, queries, orders.size());
    }
    
    public PerformanceResult testJdbcNaiveLoad() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // First query: Load all orders
        List<Order> orders = orderJdbcRepository.getJdbcTemplate().query(
            "SELECT id, order_number, customer_name, customer_email, order_date, total_amount, status, created_at FROM orders",
            (rs, rowNum) -> {
                Order order = new Order();
                order.setId(rs.getLong("id"));
                order.setOrderNumber(rs.getString("order_number"));
                order.setCustomerName(rs.getString("customer_name"));
                order.setCustomerEmail(rs.getString("customer_email"));
                order.setOrderDate(rs.getTimestamp("order_date").toLocalDateTime());
                order.setTotalAmount(rs.getBigDecimal("total_amount"));
                order.setStatus(OrderStatus.valueOf(rs.getString("status")));
                order.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
                order.setItems(new ArrayList<>());
                return order;
            }
        );
        
        // N additional queries: Load items for each order separately (mimics N+1)
        int totalItems = 0;
        for (Order order : orders) {
            List<OrderItem> items = orderJdbcRepository.getJdbcTemplate().query(
                "SELECT id, product_id, quantity, unit_price, subtotal FROM order_items WHERE order_id = ?",
                (ps) -> ps.setLong(1, order.getId()),
                (rs, rowNum) -> {
                    OrderItem item = new OrderItem();
                    item.setId(rs.getLong("id"));
                    item.setOrder(order);
                    item.setProductId(rs.getLong("product_id"));
                    item.setQuantity(rs.getInt("quantity"));
                    item.setUnitPrice(rs.getBigDecimal("unit_price"));
                    item.setSubtotal(rs.getBigDecimal("subtotal"));
                    return item;
                }
            );
            order.setItems(items);
            totalItems += items.size();
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Naive (N+1): {}ms, {} queries, {} items loaded", duration, queries, totalItems);
        
        return new PerformanceResult("JDBC Naive (1 + N queries)", duration, queries, orders.size());
    }
    
    @Transactional(readOnly = true)
    public PerformanceResult testJdbcOptimizedLoad() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Single query with JOIN - optimized
        List<Order> orders = orderJdbcRepository.findAllWithItems();
        
        int totalItems = 0;
        for (Order order : orders) {
            totalItems += order.getItems().size();
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Optimized (JOIN): {}ms, {} queries, {} items loaded", duration, queries, totalItems);
        
        return new PerformanceResult("JDBC Optimized (Single JOIN)", duration, queries, orders.size());
    }
    
    @Transactional
    public void setupTestData(int orderCount, int itemsPerOrder) {
        // Clean first
        cleanupOrders();
        
        List<Order> orders = new ArrayList<>();
        
        for (int i = 0; i < orderCount; i++) {
            Order order = new Order();
            order.setOrderNumber("ORD-" + UUID.randomUUID().toString().substring(0, 8));
            order.setCustomerName("Customer-" + i);
            order.setCustomerEmail("customer" + i + "@test.com");
            order.setOrderDate(LocalDateTime.now().minusDays(random.nextInt(90)));
            order.setStatus(OrderStatus.CONFIRMED);
            
            BigDecimal total = BigDecimal.ZERO;
            
            for (int j = 0; j < itemsPerOrder; j++) {
                OrderItem item = new OrderItem();
                item.setOrder(order);
                item.setProductId((long) (random.nextInt(1000) + 1));
                item.setQuantity(random.nextInt(5) + 1);
                item.setUnitPrice(BigDecimal.valueOf(10 + random.nextDouble() * 90));
                item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
                
                order.getItems().add(item);
                total = total.add(item.getSubtotal());
            }
            
            order.setTotalAmount(total);
            orders.add(order);
        }
        
        orderRepository.saveAll(orders);
        orderRepository.flush();
        
        log.info("Created {} orders with {} items each", orderCount, itemsPerOrder);
    }
    
    @Transactional
    public void cleanupOrders() {
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
    }
}

