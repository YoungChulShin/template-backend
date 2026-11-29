package com.example.member.application.domain.member;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumberTest {
    @Test
    void comparesNumbersUsingTheirNormalizedDigits() {
        var formatted = new PhoneNumber("010-1234-5678");

        assertEquals("01012345678", formatted.value());
        assertEquals(new PhoneNumber("01012345678"), formatted);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"---", " ", "010 1234", "010A1234", "０１０"})
    void rejectsInputThatDoesNotNormalizeToAsciiDigits(String input) {
        assertThrows(IllegalArgumentException.class, () -> new PhoneNumber(input));
    }
}
