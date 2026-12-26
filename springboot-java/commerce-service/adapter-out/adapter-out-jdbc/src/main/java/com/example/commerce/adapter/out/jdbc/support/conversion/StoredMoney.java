package com.example.commerce.adapter.out.jdbc.support.conversion;

import com.example.commerce.application.domain.shared.Money;
import java.math.BigDecimal;
import org.springframework.util.Assert;

/** DECIMAL(19, 2) 컬럼에 금액을 정확히 저장할 수 있는지 검증한다. */
public final class StoredMoney {
    static final int SCALE = 2;
    private static final int PRECISION = 19;
    private static final BigDecimal UPPER_BOUND = BigDecimal.TEN.pow(PRECISION - SCALE);

    private StoredMoney() {}

    public static void requireStorable(Money money, String subject) {
        var amount = money.getAmount();
        Assert.isTrue(amount.compareTo(UPPER_BOUND) < 0, subject + "이 저장 가능한 최대 금액을 초과했습니다.");
        Assert.isTrue(amount.stripTrailingZeros().scale() <= SCALE, subject + "은 소수 둘째 자리까지 저장할 수 있습니다.");
    }
}
