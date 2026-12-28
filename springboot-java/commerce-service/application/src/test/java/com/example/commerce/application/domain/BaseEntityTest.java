package com.example.commerce.application.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.shared.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("엔티티 비교")
class BaseEntityTest {
    @Test
    @DisplayName("종류와 ID가 같으면 다른 값이 달라도 같은 엔티티다")
    void equalsByTypeAndId() {
        var product = Product.of(1L, "텀블러", Money.ZERO, 1, SaleStatus.ON_SALE);

        assertThat(product)
                .isEqualTo(Product.of(1L, "컵", Money.ZERO, 5, SaleStatus.STOPPED))
                .hasSameHashCodeAs(Product.of(1L, "컵", Money.ZERO, 5, SaleStatus.STOPPED))
                .isNotEqualTo(Product.of(2L, "텀블러", Money.ZERO, 1, SaleStatus.ON_SALE))
                .isNotEqualTo(new OtherEntity(1L));
    }

    @Test
    @DisplayName("저장하기 전의 엔티티는 값이 같아도 자기 자신과만 같다")
    void newEntityEqualsOnlyItself() {
        var command = new RegisterProductCommand("텀블러", Money.ZERO, 1);
        var product = Product.register(command);

        assertThat(product).isEqualTo(product).isNotEqualTo(Product.register(command));
    }

    private static final class OtherEntity extends BaseEntity {
        private OtherEntity(Long id) {
            super(id);
        }
    }
}
