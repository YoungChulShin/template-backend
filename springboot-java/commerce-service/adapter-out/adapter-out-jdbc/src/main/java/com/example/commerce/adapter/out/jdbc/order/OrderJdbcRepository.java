package com.example.commerce.adapter.out.jdbc.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderStatus;
import java.time.Instant;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

interface OrderJdbcRepository extends ListCrudRepository<Order, Long> {
    /**
     * 주문항목은 생성 후 바뀌지 않으므로, save로 주문항목을 삭제·재삽입하지 않고 주문 행만 갱신한다.
     * 이벤트와 콜백을 거치지 않으므로 버전 조건과 증가, 수정 시각을 쿼리에 직접 쓴다.
     *
     * @return 읽은 버전과 같아 갱신했으면 {@code true}
     */
    @Modifying
    @Query("""
            UPDATE orders SET status = :status, version = version + 1, updated_at = :updatedAt
            WHERE id = :id AND version = :version
            """)
    boolean updateStatus(
            @Param("id") long id,
            @Param("status") OrderStatus status,
            @Param("version") long version,
            @Param("updatedAt") Instant updatedAt);
}
