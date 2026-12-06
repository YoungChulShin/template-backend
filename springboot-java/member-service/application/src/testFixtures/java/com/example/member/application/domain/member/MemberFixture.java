package com.example.member.application.domain.member;

import static org.instancio.Select.field;

import java.time.Instant;
import org.instancio.Instancio;

public final class MemberFixture {
    private MemberFixture() {}

    public static Member createMember(Instant registeredAt) {
        return createMember(createRegisterMemberCommand(), registeredAt);
    }

    public static Member createMember(RegisterMemberCommand command, Instant registeredAt) {
        return Member.register(command, registeredAt);
    }

    public static RegisterMemberCommand createRegisterMemberCommand() {
        var phoneNumber = new PhoneNumber(
                "010" + Instancio.gen().string().digits().length(8).get());

        return Instancio.of(RegisterMemberCommand.class)
                .set(field(RegisterMemberCommand::phoneNumber), phoneNumber)
                .create();
    }
}
