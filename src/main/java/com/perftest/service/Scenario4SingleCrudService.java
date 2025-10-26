package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.entity.Product;
import com.perftest.repository.jpa.ProductRepository;
import com.perftest.util.QueryCounter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario4SingleCrudService {
    
    private final ProductRepository productRepository;
    private final JdbcTemplate jdbcTemplate;
    private final QueryCounter queryCounter;
    private final Scenario1BulkInsertService scenario1Service;
    private final Random random = new Random();
    
    public ComparisonResult runSingleCrudComparison(int operationCount) {
        log.info("Starting Single CRUD Scenario with {} operations", operationCount);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Setup: Create base data
        setupTestData(5000);
        
        // Test 1: JPA - Single operations with caching
        results.add(testJpaSingleOperations(operationCount));
        
        // Test 2: JDBC - Single operations without caching
        results.add(testJdbcSingleOperations(operationCount));
        
        // Calculate comparison
        PerformanceResult jpaResult = results.get(0);
        PerformanceResult jdbcResult = results.get(1);
        
        String winner;
        String speedupDesc;
        if (jpaResult.getTimeMs() < jdbcResult.getTimeMs()) {
            double speedup = (double) jdbcResult.getTimeMs() / jpaResult.getTimeMs();
            winner = "JPA";
            speedupDesc = String.format("JPA is %.2fx faster due to first-level cache", speedup);
        } else {
            double speedup = (double) jpaResult.getTimeMs() / jdbcResult.getTimeMs();
            winner = "JDBC";
            speedupDesc = String.format("JDBC is %.2fx faster", speedup);
        }
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 4: Single Record CRUD Operations");
        comparison.setScenarioDescription(
            String.format("Performing %,d individual read-update operations", operationCount)
        );
        comparison.setResults(results);
        comparison.setWinner(winner);
        comparison.setSpeedupDescription(speedupDesc);
        comparison.setExplanation(
            "JPA's first-level cache (session cache) shines here. When you read the same entity " +
            "multiple times in a transaction, JPA returns it from cache without hitting the database. " +
            "JDBC executes a query every time. For single operations with repeated reads, JPA wins!"
        );
        
        log.info("Single CRUD Results - JPA: {}ms ({}q), JDBC: {}ms ({}q)", 
            jpaResult.getTimeMs(), jpaResult.getQueriesExecuted(),
            jdbcResult.getTimeMs(), jdbcResult.getQueriesExecuted());
        
        // Cleanup
        scenario1Service.cleanupProducts();
        
        return comparison;
    }
    
    @Transactional
    public PerformanceResult testJpaSingleOperations(int count) {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        List<Long> productIds = productRepository.findAll().stream()
            .limit(count)
            .map(Product::getId)
            .toList();
        
        int updates = 0;
        for (Long id : productIds) {
            // Find by ID - JPA will use first-level cache on repeated access
            Product product = productRepository.findById(id).orElse(null);
            if (product != null) {
                // Update price
                product.setPrice(product.getPrice().multiply(new BigDecimal("1.05")));
                product.setUpdatedAt(LocalDateTime.now());
                productRepository.save(product);
                updates++;
                
                // Read again to verify - comes from cache, no DB hit
                productRepository.findById(id);
            }
        }
        
        productRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Single CRUD: {}ms, {} queries, {} updates", duration, queries, updates);
        return new PerformanceResult("JPA with First-Level Cache", duration, queries, updates);
    }
    
    public PerformanceResult testJdbcSingleOperations(int count) {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        List<Long> productIds = jdbcTemplate.queryForList(
            "SELECT id FROM products LIMIT ?", Long.class, count
        );
        
        int updates = 0;
        for (Long id : productIds) {
            // Select - no caching, hits DB every time
            BigDecimal price = jdbcTemplate.queryForObject(
                "SELECT price FROM products WHERE id = ?", 
                BigDecimal.class, id
            );
            
            if (price != null) {
                // Update
                jdbcTemplate.update(
                    "UPDATE products SET price = ?, updated_at = ? WHERE id = ?",
                    price.multiply(new BigDecimal("1.05")), LocalDateTime.now(), id
                );
                updates++;
                
                // Read again to verify - hits DB again (no cache)
                jdbcTemplate.queryForObject(
                    "SELECT price FROM products WHERE id = ?", 
                    BigDecimal.class, id
                );
            }
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Single CRUD: {}ms, {} queries, {} updates", duration, queries, updates);
        return new PerformanceResult("JDBC without Caching", duration, queries, updates);
    }
    
    private void setupTestData(int count) {
        scenario1Service.cleanupProducts();
        scenario1Service.testJdbcBatchInsert(count);
    }
}

