package com.example.commerce.adapter.out.jdbc.support.conversion;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;

/** 일시를 UTC 기준 마이크로초 단위의 DATETIME 값으로 저장한다. */
final class InstantConverters {
    private InstantConverters() {}

    @WritingConverter
    static final class InstantToLocalDateTime implements Converter<Instant, LocalDateTime> {
        @Override
        public LocalDateTime convert(Instant source) {
            return LocalDateTime.ofInstant(source, ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        }
    }

    @ReadingConverter
    static final class LocalDateTimeToInstant implements Converter<LocalDateTime, Instant> {
        @Override
        public Instant convert(LocalDateTime source) {
            return source.toInstant(ZoneOffset.UTC);
        }
    }
}
