package com.example.member.application.service.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.port.in.member.MemberRegister;
import com.example.member.application.port.out.member.MemberRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberModifyService implements MemberRegister {
    private final MemberRepository memberRepository;

    @Override
    @Transactional
    public Member register(RegisterMemberCommand command) {
        checkDuplicatePhoneNumber(command.phoneNumber());

        var member = Member.register(command, Instant.now());

        return memberRepository.save(member);
    }

    private void checkDuplicatePhoneNumber(PhoneNumber phoneNumber) {
        if (memberRepository.existsByPhoneNumber(phoneNumber)) {
            throw new DuplicatePhoneNumberException();
        }
    }
}
