package com.perftest.repository.jdbc;

import com.perftest.entity.Order;
import com.perftest.entity.OrderItem;
import com.perftest.entity.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class OrderJdbcRepository {
    
    private final JdbcTemplate jdbcTemplate;
    
    public JdbcTemplate getJdbcTemplate() {
        return jdbcTemplate;
    }
    
    // Single query with JOIN - NO N+1 problem
    public List<Order> findAllWithItems() {
        String sql = """
            SELECT 
                o.id as order_id, o.order_number, o.customer_name, o.customer_email,
                o.order_date, o.total_amount, o.status, o.created_at,
                oi.id as item_id, oi.product_id, oi.quantity, oi.unit_price, oi.subtotal
            FROM orders o
            LEFT JOIN order_items oi ON o.id = oi.order_id
            ORDER BY o.id, oi.id
            """;
        
        Map<Long, Order> orderMap = new HashMap<>();
        
        jdbcTemplate.query(sql, (rs) -> {
            Long orderId = rs.getLong("order_id");
            Order order = orderMap.get(orderId);
            
            if (order == null) {
                order = new Order();
                order.setId(orderId);
                order.setOrderNumber(rs.getString("order_number"));
                order.setCustomerName(rs.getString("customer_name"));
                order.setCustomerEmail(rs.getString("customer_email"));
                order.setOrderDate(rs.getTimestamp("order_date").toLocalDateTime());
                order.setTotalAmount(rs.getBigDecimal("total_amount"));
                order.setStatus(OrderStatus.valueOf(rs.getString("status")));
                order.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
                order.setItems(new ArrayList<>());
                orderMap.put(orderId, order);
            }
            
            Long itemId = rs.getLong("item_id");
            if (!rs.wasNull()) {
                OrderItem item = new OrderItem();
                item.setId(itemId);
                item.setOrder(order);
                item.setProductId(rs.getLong("product_id"));
                item.setQuantity(rs.getInt("quantity"));
                item.setUnitPrice(rs.getBigDecimal("unit_price"));
                item.setSubtotal(rs.getBigDecimal("subtotal"));
                order.getItems().add(item);
            }
        });
        
        return new ArrayList<>(orderMap.values());
    }
    
    public void deleteAll() {
        jdbcTemplate.execute("DELETE FROM order_items");
        jdbcTemplate.execute("DELETE FROM orders");
    }
}

