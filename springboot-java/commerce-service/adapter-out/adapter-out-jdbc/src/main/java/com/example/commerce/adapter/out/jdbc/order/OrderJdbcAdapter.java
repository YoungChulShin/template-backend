package com.example.commerce.adapter.out.jdbc.order;

import com.example.commerce.adapter.out.jdbc.support.conversion.StoredMoney;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.support.page.Page;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.Assert;

class OrderJdbcAdapter implements OrderRepository {
    private final OrderJdbcRepository repository;
    private final JdbcClient jdbcClient;

    OrderJdbcAdapter(OrderJdbcRepository repository, JdbcClient jdbcClient) {
        this.repository = repository;
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Order save(Order order) {
        Assert.isNull(order.getId(), "신규 주문만 저장할 수 있습니다.");
        order.getItems().forEach(item -> StoredMoney.requireStorable(item.getOrderPrice(), "주문 가격"));

        var saved = repository.save(order);

        return repository.findById(saved.getId()).orElseThrow();
    }

    @Override
    public Optional<Order> findById(long id) {
        return repository.findById(id);
    }

    @Override
    public void update(Order order) {
        Assert.notNull(order.getId(), "저장된 주문만 수정할 수 있습니다.");

        if (!repository.updateStatus(order.getId(), order.getStatus(), order.getVersion(), Instant.now())) {
            throw new OrderConcurrentModificationException();
        }
    }

    /** 목록에는 주문항목이 필요 없으므로 애그리거트 대신 총액을 집계한 요약을 읽는다. 총액은 {@link Order#getTotalAmount()}와 같은 규칙이다. */
    @Override
    public Page<OrderSummary> findAll(long memberId, OrderSearch search) {
        var statusCondition = search.status().isPresent() ? "AND o.status = :status" : "";
        var status = search.status().map(OrderStatus::name).orElse(null);

        var summaries = jdbcClient
                .sql("""
                        SELECT o.id, o.status, o.ordered_at, SUM(i.order_price * i.quantity) AS total_amount
                        FROM orders o
                        JOIN order_items i ON i.order_id = o.id
                        WHERE o.member_id = :memberId %s
                        GROUP BY o.id
                        ORDER BY o.id DESC
                        LIMIT :size OFFSET :offset
                        """.formatted(statusCondition))
                .param("memberId", memberId)
                .param("status", status)
                .param("size", search.size())
                .param("offset", (long) search.page() * search.size())
                .query(OrderJdbcAdapter::toSummary)
                .list();
        var total = jdbcClient
                .sql("SELECT COUNT(*) FROM orders o WHERE o.member_id = :memberId " + statusCondition)
                .param("memberId", memberId)
                .param("status", status)
                .query(Long.class)
                .single();

        return new Page<>(summaries, search.page(), search.size(), total);
    }

    private static OrderSummary toSummary(ResultSet row, int rowNum) throws SQLException {
        return new OrderSummary(
                row.getLong("id"),
                OrderStatus.valueOf(row.getString("status")),
                Money.of(row.getBigDecimal("total_amount")),
                row.getObject("ordered_at", LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }
}
