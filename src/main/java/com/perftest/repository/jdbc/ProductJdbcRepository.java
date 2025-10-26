package com.perftest.repository.jdbc;

import com.perftest.entity.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ProductJdbcRepository {
    
    private final JdbcTemplate jdbcTemplate;
    
    public JdbcTemplate getJdbcTemplate() {
        return jdbcTemplate;
    }
    
    private final RowMapper<Product> productRowMapper = (rs, rowNum) -> {
        Product product = new Product();
        product.setId(rs.getLong("id"));
        product.setName(rs.getString("name"));
        product.setDescription(rs.getString("description"));
        product.setPrice(rs.getBigDecimal("price"));
        product.setCategory(rs.getString("category"));
        product.setStockQuantity(rs.getInt("stock_quantity"));
        product.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
        product.setUpdatedAt(rs.getTimestamp("updated_at").toLocalDateTime());
        return product;
    };
    
    public void batchInsert(List<Product> products) {
        String sql = """
            INSERT INTO products (id, name, description, price, category, stock_quantity, created_at, updated_at)
            VALUES (nextval('product_sequence'), ?, ?, ?, ?, ?, ?, ?)
            """;
        
        jdbcTemplate.batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                Product product = products.get(i);
                ps.setString(1, product.getName());
                ps.setString(2, product.getDescription());
                ps.setBigDecimal(3, product.getPrice());
                ps.setString(4, product.getCategory());
                ps.setInt(5, product.getStockQuantity());
                ps.setTimestamp(6, Timestamp.valueOf(product.getCreatedAt()));
                ps.setTimestamp(7, Timestamp.valueOf(product.getUpdatedAt()));
            }
            
            @Override
            public int getBatchSize() {
                return products.size();
            }
        });
    }
    
    public List<Product> findByCategory(String category) {
        String sql = "SELECT * FROM products WHERE category = ?";
        return jdbcTemplate.query(sql, productRowMapper, category);
    }
    
    public void deleteAll() {
        jdbcTemplate.execute("DELETE FROM products");
    }
}

