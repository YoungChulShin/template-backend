package com.example.commerce.bootstrap.api.testsupport;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.order.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

/** 주문 조회 API 테스트용. 주문하기 API는 회원 서비스가 필요하므로 주문을 저장소로 바로 저장한다. */
public abstract class OrderHttpIntegrationTest extends ProductHttpIntegrationTest {
    protected static final Instant ORDERED_AT = Instant.parse("2026-12-20T01:23:45.123456Z");

    @Autowired
    private OrderRepository orders;

    /** 12500.50원 상품 2개와 1개, 두 항목으로 된 주문을 저장한다. 총액은 37501.50원이다. */
    protected long saveOrder(long memberId, long productId) {
        var price = Money.of(new BigDecimal("12500.50"));
        var command = new PlaceOrderCommand(
                memberId,
                List.of(
                        new PlaceOrderCommand.Item(productId, "텀블러", price, 2),
                        new PlaceOrderCommand.Item(productId, "텀블러", price, 1)));

        return orders.save(Order.place(command, ORDERED_AT)).getId();
    }
}
