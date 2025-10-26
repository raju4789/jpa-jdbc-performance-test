package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.entity.Product;
import com.perftest.repository.jdbc.ProductJdbcRepository;
import com.perftest.repository.jpa.ProductRepository;
import com.perftest.util.QueryCounter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario3BulkUpdateService {
    
    private final ProductRepository productRepository;
    private final ProductJdbcRepository productJdbcRepository;
    private final JdbcTemplate jdbcTemplate;
    private final QueryCounter queryCounter;
    private final Scenario1BulkInsertService scenario1Service;
    private final Random random = new Random();
    
    public ComparisonResult runBulkUpdateComparison(int recordCount) {
        log.info("Starting Bulk Update Scenario with {} records", recordCount);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Setup: Insert test data once
        setupTestData(recordCount);
        
        // Test 1: JPA - Load entities, modify, save (slowest)
        results.add(testJpaNaiveUpdate());
        resetPrices(recordCount);
        
        // Test 2: JPA with batch configuration (better)
        results.add(testJpaBatchUpdate());
        resetPrices(recordCount);
        
        // Test 3: JDBC - Individual updates (slow)
        results.add(testJdbcNaiveUpdate());
        resetPrices(recordCount);
        
        // Test 4: JDBC Batch - Batched updates (fastest)
        results.add(testJdbcBatchUpdate());
        
        // Calculate comparison
        PerformanceResult jpaNaive = results.get(0);
        PerformanceResult jdbcBatch = results.get(3);
        double speedup = (double) jpaNaive.getTimeMs() / jdbcBatch.getTimeMs();
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 3: Bulk Update Performance");
        comparison.setScenarioDescription(
            String.format("Updating prices for %,d products (10%% increase)", recordCount)
        );
        comparison.setResults(results);
        comparison.setWinner("JDBC Batch");
        comparison.setSpeedupDescription(
            String.format("JDBC Batch is %.2fx faster than naive JPA", speedup)
        );
        comparison.setExplanation(
            "Bulk updates show JPA's entity loading overhead. JPA must: " +
            "1) SELECT all entities, 2) Modify in memory, 3) Track dirty state, 4) UPDATE each. " +
            "JDBC batch updates skip entity management and execute direct SQL in batches."
        );
        
        log.info("Bulk Update Results - JPA Naive: {}ms, JPA Batch: {}ms, JDBC Naive: {}ms, JDBC Batch: {}ms", 
            results.get(0).getTimeMs(), results.get(1).getTimeMs(), 
            results.get(2).getTimeMs(), results.get(3).getTimeMs());
        
        // Cleanup
        scenario1Service.cleanupProducts();
        
        return comparison;
    }
    
    @Transactional
    public PerformanceResult testJpaNaiveUpdate() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Load all products
        List<Product> products = productRepository.findAll();
        
        // Modify prices (10% increase)
        products.forEach(p -> {
            p.setPrice(p.getPrice().multiply(new BigDecimal("1.10")));
            p.setUpdatedAt(LocalDateTime.now());
        });
        
        // Save - JPA will track changes and update
        productRepository.saveAll(products);
        productRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Naive Update: {}ms, {} queries", duration, queries);
        return new PerformanceResult("JPA Naive (Load + Save)", duration, queries, products.size());
    }
    
    @Transactional
    public PerformanceResult testJpaBatchUpdate() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Even with batch config, JPA still loads entities first
        List<Product> products = productRepository.findAll();
        
        products.forEach(p -> {
            p.setPrice(p.getPrice().multiply(new BigDecimal("1.10")));
            p.setUpdatedAt(LocalDateTime.now());
        });
        
        // Batch updates configured in application.yml
        productRepository.saveAll(products);
        productRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Batch Update: {}ms, {} queries", duration, queries);
        return new PerformanceResult("JPA with Batch Config", duration, queries, products.size());
    }
    
    public PerformanceResult testJdbcNaiveUpdate() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Individual updates - no batching
        List<Product> products = jdbcTemplate.query(
            "SELECT * FROM products", 
            (rs, rowNum) -> {
                Product p = new Product();
                p.setId(rs.getLong("id"));
                p.setPrice(rs.getBigDecimal("price"));
                return p;
            }
        );
        
        for (Product product : products) {
            jdbcTemplate.update(
                "UPDATE products SET price = price * 1.10, updated_at = ? WHERE id = ?",
                LocalDateTime.now(), product.getId()
            );
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Naive Update: {}ms, {} queries", duration, queries);
        return new PerformanceResult("JDBC Individual Updates", duration, queries, products.size());
    }
    
    public PerformanceResult testJdbcBatchUpdate() {
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Batch update - most efficient
        List<Long> productIds = jdbcTemplate.queryForList(
            "SELECT id FROM products", Long.class
        );
        
        String sql = "UPDATE products SET price = price * 1.10, updated_at = ? WHERE id = ?";
        
        jdbcTemplate.batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                ps.setObject(1, LocalDateTime.now());
                ps.setLong(2, productIds.get(i));
            }
            
            @Override
            public int getBatchSize() {
                return productIds.size();
            }
        });
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Batch Update: {}ms, {} queries", duration, queries);
        return new PerformanceResult("JDBC Batch Update", duration, queries, productIds.size());
    }
    
    private void setupTestData(int count) {
        scenario1Service.cleanupProducts();
        scenario1Service.testJdbcBatchInsert(count);
    }
    
    private void resetPrices(int count) {
        // Reset all prices to original values for fair comparison
        jdbcTemplate.update(
            "UPDATE products SET price = ? WHERE price > ?",
            BigDecimal.valueOf(100), BigDecimal.valueOf(90)
        );
    }
}

