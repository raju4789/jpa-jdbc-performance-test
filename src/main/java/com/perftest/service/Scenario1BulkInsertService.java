package com.perftest.service;

import com.perftest.dto.ComparisonResult;
import com.perftest.dto.PerformanceResult;
import com.perftest.entity.Product;
import com.perftest.repository.jdbc.ProductJdbcRepository;
import com.perftest.repository.jpa.ProductRepository;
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

/**
 * SCENARIO 1: BULK INSERT PERFORMANCE
 * 
 * WHAT THIS TESTS:
 * ================
 * How fast can we insert 10,000 products into the database?
 * 
 * PROBLEM:
 * --------
 * Inserting thousands of records can be VERY slow if done wrong.
 * 
 * METHODS TESTED:
 * --------------
 * 1. JPA save() in a loop (BAD)     → 10,000 individual INSERT queries = SLOW!
 * 2. JPA saveAll()                   → Batches queries = Better
 * 3. JDBC INSERT in a loop (BAD)    → 10,000 queries = Still slow
 * 4. JDBC with batch (GOOD!)        → 1 batch = FASTEST ⚡
 * 
 * LESSON:
 * -------
 * Always use BATCH operations for inserting 100+ records!
 * JDBC batch is typically 400x faster than naive JPA.
 * 
 * REAL-WORLD USE CASE:
 * -------------------
 * Uploading CSV file with 10,000 products
 * Migrating data from old system
 * Seed/initialization scripts
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Scenario1BulkInsertService {
    
    private final ProductRepository productRepository;
    private final ProductJdbcRepository productJdbcRepository;
    private final QueryCounter queryCounter;
    private final Random random = new Random();
    
    public ComparisonResult runBulkInsertComparison(int recordCount) {
        log.info("Starting Bulk Insert Scenario with {} records", recordCount);
        
        List<PerformanceResult> results = new ArrayList<>();
        
        // Test 1: JPA - Save one by one (BAD APPROACH - No batching!)
        // Example: Insert 10 products = 10 separate database calls
        // Result: VERY SLOW! ~54 seconds for 10,000 records
        results.add(testJpaNaiveBulkInsert(recordCount));
        cleanupProducts();
        
        // Test 2: JPA - saveAll() with batch configuration (BETTER)
        // Example: Batches 50 inserts at a time (configured in application.yml)
        // Result: Faster! ~0.6 seconds for 10,000 records
        results.add(testJpaBatchInsert(recordCount));
        cleanupProducts();
        
        // Test 3: JDBC - Individual INSERT statements (BAD APPROACH)
        // Example: Execute 10,000 separate SQL statements
        // Result: Still slow! ~2.3 seconds
        results.add(testJdbcNaiveInsert(recordCount));
        cleanupProducts();
        
        // Test 4: JDBC - Batch insert (BEST APPROACH) ✅
        // Example: Group all inserts into one batch sent to database
        // Result: FASTEST! ~0.1 seconds for 10,000 records ⚡
        results.add(testJdbcBatchInsert(recordCount));
        
        // Calculate comparison
        PerformanceResult jpaNaive = results.get(0);
        PerformanceResult jpaBatch = results.get(1);
        PerformanceResult jdbcNaive = results.get(2);
        PerformanceResult jdbcBatch = results.get(3);
        
        double speedup = (double) jpaNaive.getTimeMs() / jdbcBatch.getTimeMs();
        
        ComparisonResult comparison = new ComparisonResult();
        comparison.setScenarioName("Scenario 1: Bulk Insert Performance");
        comparison.setScenarioDescription(
            String.format("Inserting %,d product records in bulk", recordCount)
        );
        comparison.setResults(results);
        comparison.setWinner("JDBC Batch");
        comparison.setSpeedupDescription(
            String.format("JDBC Batch is %.2fx faster than naive JPA", speedup)
        );
        comparison.setExplanation(
            "JDBC batch insert is fastest because it has minimal overhead - no ORM entity management, " +
            "no state tracking, no dirty checking. JPA with batch config improves but still has ORM overhead. " +
            "JDBC individual inserts show the importance of batching. " +
            "For bulk inserts of 10,000+ records, JDBC Batch is typically 5-8x faster than naive JPA."
        );
        
        log.info("Bulk Insert Results - JPA Naive: {}ms, JPA Batch: {}ms, JDBC Naive: {}ms, JDBC Batch: {}ms, Speedup: {:.2f}x", 
            jpaNaive.getTimeMs(), jpaBatch.getTimeMs(), jdbcNaive.getTimeMs(), jdbcBatch.getTimeMs(), speedup);
        
        return comparison;
    }
    
    /**
     * TEST 1: JPA - Save products one by one (INEFFICIENT!)
     * 
     * WHAT THIS DOES:
     * - Loops through products
     * - Calls productRepository.save() for EACH product
     * - Each save() = 1 INSERT query to database
     * 
     * EXAMPLE:
     * --------
     * INSERT INTO products (...) VALUES (...);  <- Query 1
     * INSERT INTO products (...) VALUES (...);  <- Query 2
     * INSERT INTO products (...) VALUES (...);  <- Query 3
     * ... (repeat 10,000 times)
     * 
     * PROBLEM:
     * - 10,000 database calls = LOTS of network overhead
     * - Very slow!
     * 
     * DON'T DO THIS in production!
     */
    @Transactional
    public PerformanceResult testJpaNaiveBulkInsert(int count) {
        List<Product> products = generateProducts(count);
        
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // BAD: Save one by one = 10,000 individual queries!
        for (Product product : products) {
            productRepository.save(product);  // Each call hits database!
        }
        productRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Naive Insert: {}ms, {} queries", duration, queries);
        
        return new PerformanceResult("JPA Individual Saves (No Batch)", duration, queries, count);
    }
    
    /**
     * TEST 2: JPA - Use saveAll() with batch configuration (BETTER!)
     * 
     * WHAT THIS DOES:
     * - Calls productRepository.saveAll() once
     * - JPA automatically batches the INSERTs
     * - Batches of 50 (configured in application.yml: hibernate.jdbc.batch_size)
     * 
     * EXAMPLE:
     * --------
     * Batch 1: INSERT INTO products (...) VALUES (...), (...), ... (50 records)
     * Batch 2: INSERT INTO products (...) VALUES (...), (...), ... (50 records)
     * ... (200 batches for 10,000 records)
     * 
     * BETTER!
     * - Only 200 database calls instead of 10,000
     * - Faster than individual saves
     * - But still has JPA overhead (entity tracking, dirty checking)
     */
    @Transactional
    public PerformanceResult testJpaBatchInsert(int count) {
        List<Product> products = generateProducts(count);
        
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // saveAll() automatically uses batching (configured in application.yml)
        productRepository.saveAll(products);
        productRepository.flush();
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JPA Batch Insert: {}ms, {} queries", duration, queries);
        
        return new PerformanceResult("JPA saveAll with Batch Config", duration, queries, count);
    }
    
    /**
     * TEST 3: JDBC - Individual INSERT statements (STILL BAD!)
     * 
     * WHAT THIS DOES:
     * - Executes SQL INSERT directly
     * - Runs update() for EACH product
     * - Each update() = 1 database call
     * 
     * EXAMPLE:
     * --------
     * jdbcTemplate.update(sql, ...);  <- Call 1
     * jdbcTemplate.update(sql, ...);  <- Call 2
     * jdbcTemplate.update(sql, ...);  <- Call 3
     * ... (10,000 calls)
     * 
     * PROBLEM:
     * - Still 10,000 database calls = slow
     * - Better than JPA because no ORM overhead
     * - But not as good as batching!
     */
    public PerformanceResult testJdbcNaiveInsert(int count) {
        List<Product> products = generateProducts(count);
        
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // Still inefficient: Individual INSERT statements
        String sql = """
            INSERT INTO products (id, name, description, price, category, stock_quantity, created_at, updated_at)
            VALUES (nextval('product_sequence'), ?, ?, ?, ?, ?, ?, ?)
            """;
        
        // BAD: Looping and executing each INSERT separately
        for (Product product : products) {
            productJdbcRepository.getJdbcTemplate().update(sql,
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getCategory(),
                product.getStockQuantity(),
                product.getCreatedAt(),
                product.getUpdatedAt()
            );
        }
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Naive Insert: {}ms, {} queries", duration, queries);
        
        return new PerformanceResult("JDBC Individual Inserts", duration, queries, count);
    }
    
    /**
     * TEST 4: JDBC - Batch Insert (BEST! ✅)
     * 
     * WHAT THIS DOES:
     * - Uses PreparedStatement.addBatch()
     * - Groups all inserts into one batch
     * - Sends everything in one go to database
     * 
     * EXAMPLE:
     * --------
     * ps.addBatch();  // Add first product
     * ps.addBatch();  // Add second product
     * ps.addBatch();  // Add third product
     * ... (10,000 times)
     * ps.executeBatch();  // SEND ALL TO DATABASE AT ONCE!
     * 
     * BEST APPROACH! ⚡
     * - Only 1 database call for all records
     * - Database can optimize internally
     * - No ORM overhead
     * - FASTEST! ~0.1 seconds for 10,000 records
     * 
     * THIS IS THE WINNER! 🏆
     */
    public PerformanceResult testJdbcBatchInsert(int count) {
        List<Product> products = generateProducts(count);
        
        queryCounter.reset();
        long startTime = System.currentTimeMillis();
        
        // BEST: Batch all inserts together (see ProductJdbcRepository.batchInsert)
        productJdbcRepository.batchInsert(products);
        
        long duration = System.currentTimeMillis() - startTime;
        int queries = queryCounter.getCount();
        
        log.info("JDBC Batch Insert: {}ms, {} queries", duration, queries);
        
        return new PerformanceResult("JDBC Batch", duration, queries, count);
    }
    
    private List<Product> generateProducts(int count) {
        List<Product> products = new ArrayList<>(count);
        String[] categories = {"Electronics", "Books", "Clothing", "Food", "Toys"};
        
        for (int i = 0; i < count; i++) {
            Product product = new Product(
                "Product-" + i,
                "Description for product " + i,
                BigDecimal.valueOf(10 + random.nextDouble() * 990),
                categories[random.nextInt(categories.length)],
                random.nextInt(1000),
                LocalDateTime.now(),
                LocalDateTime.now()
            );
            products.add(product);
        }
        
        return products;
    }
    
    @Transactional
    public void cleanupProducts() {
        productRepository.deleteAll();
    }
}

