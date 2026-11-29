package com.example.member.application.service.member;

import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import com.example.member.application.port.driven.member.MemberRepository;
import com.example.member.application.port.driving.member.MemberRegister;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberRegisterService implements MemberRegister {
    private final MemberRepository memberRepository;
    private final Clock clock;

    @Override
    @Transactional
    public Member register(RegisterMemberCommand command) {
        checkDuplicatePhoneNumber(command.phoneNumber());

        var member = Member.register(command, clock.instant());

        return memberRepository.save(member);
    }

    private void checkDuplicatePhoneNumber(PhoneNumber phoneNumber) {
        if (memberRepository.existsByPhoneNumber(phoneNumber)) {
            throw new DuplicatePhoneNumberException();
        }
    }
}
