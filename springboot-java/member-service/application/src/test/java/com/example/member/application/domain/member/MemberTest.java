package com.example.member.application.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("회원")
class MemberTest {
    @Test
    @DisplayName("가입한 회원은 이름, 휴대폰 번호, 성별과 가입일시를 보관한다")
    void createsMemberWithRegistrationDetails() {
        var command = MemberFixture.createRegisterMemberCommand();
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        var member = Member.register(command, registeredAt);

        assertThat(member.getName()).isEqualTo(command.name());
        assertThat(member.getPhoneNumber()).isEqualTo(command.phoneNumber());
        assertThat(member.getGender()).isEqualTo(command.gender());
        assertThat(member.getRegisteredAt()).isEqualTo(registeredAt);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("회원 ID가 0 이하이면 저장된 회원을 생성할 수 없다")
    void rejectsNonPositiveId(long id) {
        var command = MemberFixture.createRegisterMemberCommand();
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Member.of(id, command.name(), command.phoneNumber(), command.gender(), registeredAt))
                .withMessage("회원 ID는 0보다 커야 합니다.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    @DisplayName("이름이 없거나 공백뿐이면 회원을 생성할 수 없다")
    void rejectsBlankName(String name) {
        var phoneNumber = new PhoneNumber("01012345678");
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        var command = new RegisterMemberCommand(name, phoneNumber, Gender.MALE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Member.register(command, registeredAt))
                .withMessage("회원 이름은 필수입니다.");
    }

    @Test
    @DisplayName("휴대폰 번호가 없으면 회원을 생성할 수 없다")
    void rejectsMissingPhoneNumber() {
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        var command = new RegisterMemberCommand("김민수", null, Gender.MALE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Member.register(command, registeredAt))
                .withMessage("휴대폰 번호는 필수입니다.");
    }

    @Test
    @DisplayName("성별이 없으면 회원을 생성할 수 없다")
    void rejectsMissingGender() {
        var phoneNumber = new PhoneNumber("01012345678");
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        var command = new RegisterMemberCommand("김민수", phoneNumber, null);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Member.register(command, registeredAt))
                .withMessage("성별은 필수입니다.");
    }

    @Test
    @DisplayName("가입일시가 없으면 회원을 생성할 수 없다")
    void rejectsMissingRegistrationTime() {
        var command = MemberFixture.createRegisterMemberCommand();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Member.register(command, null))
                .withMessage("가입일시는 필수입니다.");
    }
}
