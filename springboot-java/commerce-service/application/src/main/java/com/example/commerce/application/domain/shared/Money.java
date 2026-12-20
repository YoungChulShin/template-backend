package com.example.commerce.application.domain.shared;

import java.math.BigDecimal;
import lombok.Getter;
import org.springframework.util.Assert;

@Getter
public final class Money {
    public static final Money ZERO = Money.of(BigDecimal.ZERO);

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        Assert.notNull(amount, "금액은 필수입니다.");
        Assert.isTrue(amount.signum() >= 0, "금액은 0 이상이어야 합니다.");

        this.amount = amount;
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public Money add(Money other) {
        Assert.notNull(other, "더할 금액은 필수입니다.");

        return Money.of(amount.add(other.amount));
    }

    public Money multiply(int multiplier) {
        Assert.isTrue(multiplier >= 0, "곱할 수는 0 이상이어야 합니다.");

        return Money.of(amount.multiply(BigDecimal.valueOf(multiplier)));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Money money && amount.compareTo(money.amount) == 0;
    }

    @Override
    public int hashCode() {
        return amount.stripTrailingZeros().hashCode();
    }
}
