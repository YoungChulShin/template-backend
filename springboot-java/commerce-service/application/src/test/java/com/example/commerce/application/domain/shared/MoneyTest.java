package com.example.commerce.application.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("금액")
class MoneyTest {
    @ParameterizedTest
    @ValueSource(strings = {"0.00", "12500.50"})
    @DisplayName("0 이상의 금액은 소수 자릿수를 보관한다")
    void keepsAmountAndScale(String value) {
        var amount = new BigDecimal(value);

        var money = Money.of(amount);

        assertThat(money.getAmount()).isEqualByComparingTo(amount);
        assertThat(money.getAmount().scale()).isEqualTo(2);
    }

    @Test
    @DisplayName("소수 자릿수가 달라도 금액이 같으면 같은 값이다")
    void comparesByAmount() {
        var money = Money.of(new BigDecimal("1000.00"));
        var sameAmount = Money.of(new BigDecimal("1000"));
        var differentAmount = Money.of(new BigDecimal("1000.01"));

        assertThat(money).isEqualTo(sameAmount).isNotEqualTo(differentAmount);
        assertThat(money.hashCode()).isEqualTo(sameAmount.hashCode());
    }

    @Test
    @DisplayName("금액이 없으면 생성할 수 없다")
    void rejectsMissingAmount() {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(null)).withMessage("금액은 필수입니다.");
    }

    @Test
    @DisplayName("금액이 음수이면 생성할 수 없다")
    void rejectsNegativeAmount() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Money.of(new BigDecimal("-0.01")))
                .withMessage("금액은 0 이상이어야 합니다.");
    }
}
