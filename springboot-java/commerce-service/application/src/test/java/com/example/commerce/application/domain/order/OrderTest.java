package com.example.commerce.application.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.commerce.application.domain.order.exception.OrderStatusNotAllowedException;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("주문")
class OrderTest {
    private static final Instant ORDERED_AT = Instant.parse("2026-12-12T00:00:00Z");

    @Test
    @DisplayName("주문자와 주문 시각을 보관하고 항목 금액의 합을 주문 총액으로 계산한다")
    void placesOrderAndCalculatesTotalAmount() {
        var firstItem = new PlaceOrderCommand.Item(10L, "텀블러", Money.of(new BigDecimal("12500.50")), 2);
        var secondItem = new PlaceOrderCommand.Item(20L, "텀블러", Money.of(new BigDecimal("300.20")), 3);

        var command = new PlaceOrderCommand(1L, List.of(firstItem, secondItem));

        var order = Order.place(command, ORDERED_AT);

        assertThat(order.getMemberId()).isEqualTo(1L);
        assertThat(order.getOrderedAt()).isEqualTo(ORDERED_AT);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order.getItems()).extracting(OrderItem::getProductId).containsExactly(10L, 20L);
        assertThat(order.getItems().getFirst().getQuantity()).isEqualTo(2);
        assertThat(order.getItems().getFirst().getItemAmount()).isEqualTo(Money.of(new BigDecimal("25001.00")));
        assertThat(order.getTotalAmount()).isEqualTo(Money.of(new BigDecimal("25901.60")));
    }

    @Test
    @DisplayName("이후 상품의 가격을 바꿔도 주문 시점의 가격과 총액을 유지한다")
    void keepsPriceAtOrderTime() {
        var originalPrice = Money.of(new BigDecimal("15.25"));
        var product = Product.of(10L, "텀블러", originalPrice, 5, SaleStatus.ON_SALE);
        var item = new PlaceOrderCommand.Item(product.getId(), "텀블러", product.getPrice(), 2);
        var order = Order.place(new PlaceOrderCommand(1L, List.of(item)), ORDERED_AT);

        product.updateInfo(new UpdateProductCommand("텀블러", Money.of(new BigDecimal("20.00"))));

        assertThat(order.getItems().getFirst().getOrderPrice()).isEqualTo(originalPrice);
        assertThat(order.getTotalAmount()).isEqualTo(Money.of(new BigDecimal("30.50")));
    }

    @Test
    @DisplayName("주문항목은 주문을 통해서만 구성할 수 있다")
    void ownsOrderItems() {
        var items = new ArrayList<>(List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.of(BigDecimal.TEN), 1)));
        var order = Order.place(new PlaceOrderCommand(1L, items), ORDERED_AT);

        items.clear();

        assertThat(order.getItems()).hasSize(1);
        assertThatThrownBy(() -> order.getItems().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("주문 명령이 없으면 주문할 수 없다")
    void rejectsMissingCommand() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.place(null, ORDERED_AT))
                .withMessage("주문 명령은 필수입니다.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("주문항목이 없으면 주문할 수 없다")
    void rejectsMissingItems(List<PlaceOrderCommand.Item> items) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.place(new PlaceOrderCommand(1L, items), ORDERED_AT))
                .withMessage("주문항목은 한 개 이상이어야 합니다.");
    }

    @Test
    @DisplayName("비어 있는 주문항목을 포함하면 주문할 수 없다")
    void rejectsNullItem() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.place(new PlaceOrderCommand(1L, Collections.singletonList(null)), ORDERED_AT))
                .withMessage("주문항목은 필수입니다.");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("주문 수량이 1보다 작으면 주문할 수 없다")
    void rejectsNonPositiveQuantity(int quantity) {
        var items = List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.of(BigDecimal.TEN), quantity));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.place(new PlaceOrderCommand(1L, items), ORDERED_AT))
                .withMessage("주문 수량은 1 이상이어야 합니다.");
    }

    @Test
    @DisplayName("주문 완료 상태의 주문을 발송하면 배송 중 상태로 바뀐다")
    void shipsOrderedOrder() {
        var order = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);

        order.ship();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPING);
    }

    @Test
    @DisplayName("주문 완료 상태가 아닌 주문은 발송할 수 없다")
    void rejectsShippingNonOrderedOrder() {
        var order = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);
        order.ship();

        assertThatThrownBy(order::ship).isInstanceOf(OrderStatusNotAllowedException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPING);
    }

    @Test
    @DisplayName("배송 중인 주문을 배송 완료하면 배송 완료 상태로 바뀐다")
    void deliversShippingOrder() {
        var order = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);
        order.ship();

        order.deliver();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    @DisplayName("발송 전이거나 이미 배송 완료한 주문은 배송 완료할 수 없다")
    void rejectsDeliveringNonShippingOrder() {
        var order = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);

        assertThatThrownBy(order::deliver).isInstanceOf(OrderStatusNotAllowedException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.ORDERED);

        order.ship();
        order.deliver();

        assertThatThrownBy(order::deliver).isInstanceOf(OrderStatusNotAllowedException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    @DisplayName("주문 완료 상태의 주문을 취소하면 취소 상태로 바뀐다")
    void cancelsOrderedOrder() {
        var order = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);

        order.cancel();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    @DisplayName("배송 중, 배송 완료, 이미 취소한 주문은 취소할 수 없다")
    void rejectsCancelingNonOrderedOrder() {
        var shipping = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);
        shipping.ship();
        var delivered = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);
        delivered.ship();
        delivered.deliver();
        var canceled = Order.place(
                new PlaceOrderCommand(1L, List.of(new PlaceOrderCommand.Item(10L, "텀블러", Money.ZERO, 1))), ORDERED_AT);
        canceled.cancel();

        for (var order : List.of(shipping, delivered, canceled)) {
            var status = order.getStatus();

            assertThatThrownBy(order::cancel).isInstanceOf(OrderStatusNotAllowedException.class);
            assertThat(order.getStatus()).isEqualTo(status);
        }
    }
}
