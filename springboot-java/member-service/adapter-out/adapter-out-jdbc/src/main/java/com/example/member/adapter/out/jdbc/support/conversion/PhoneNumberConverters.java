package com.example.member.adapter.out.jdbc.support.conversion;

import com.example.member.application.domain.member.PhoneNumber;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;

final class PhoneNumberConverters {
    private PhoneNumberConverters() {}

    @WritingConverter
    static final class PhoneNumberToString implements Converter<PhoneNumber, String> {
        @Override
        public String convert(PhoneNumber source) {
            return source.value();
        }
    }

    @ReadingConverter
    static final class StringToPhoneNumber implements Converter<String, PhoneNumber> {
        @Override
        public PhoneNumber convert(String source) {
            return new PhoneNumber(source);
        }
    }
}
