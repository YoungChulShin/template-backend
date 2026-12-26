package com.example.commerce.adapter.out.jdbc.support.conversion;

import com.example.commerce.application.domain.shared.Money;
import java.math.BigDecimal;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;

/** 금액을 DECIMAL(19, 2) 컬럼 값으로 변환한다. 저장 범위 검증은 {@link StoredMoney}가 저장 전에 수행한다. */
final class MoneyConverters {
    private MoneyConverters() {}

    @WritingConverter
    static final class MoneyToBigDecimal implements Converter<Money, BigDecimal> {
        @Override
        public BigDecimal convert(Money source) {
            return source.getAmount().setScale(StoredMoney.SCALE);
        }
    }

    @ReadingConverter
    static final class BigDecimalToMoney implements Converter<BigDecimal, Money> {
        @Override
        public Money convert(BigDecimal source) {
            return Money.of(source);
        }
    }
}
