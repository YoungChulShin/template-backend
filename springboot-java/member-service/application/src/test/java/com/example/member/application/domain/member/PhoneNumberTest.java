package com.example.member.application.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("휴대폰 번호")
class PhoneNumberTest {
    @Test
    @DisplayName("하이픈 유무와 관계없이 같은 휴대폰 번호로 비교한다")
    void comparesNumbersUsingTheirNormalizedDigits() {
        var formatted = new PhoneNumber("010-1234-5678");

        assertThat(formatted.value()).isEqualTo("01012345678");
        assertThat(formatted).isEqualTo(new PhoneNumber("01012345678"));
    }

    @ParameterizedTest
    @DisplayName("하이픈을 제거한 값이 비어 있거나 숫자 이외의 문자가 있으면 거부한다")
    @NullAndEmptySource
    @ValueSource(strings = {"---", " ", "010 1234", "010A1234", "０１０"})
    void rejectsInputThatDoesNotNormalizeToAsciiDigits(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PhoneNumber(input));
    }
}
