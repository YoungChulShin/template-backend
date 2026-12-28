package com.example.member.application.service.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.exception.MemberNotFoundException;
import com.example.member.application.port.in.member.MemberFinder;
import com.example.member.application.port.out.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberQueryService implements MemberFinder {
    private final MemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public Member find(long memberId) {
        return memberRepository.findById(memberId).orElseThrow(MemberNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Member find(PhoneNumber phoneNumber) {
        return memberRepository.findByPhoneNumber(phoneNumber).orElseThrow(MemberNotFoundException::new);
    }
}
