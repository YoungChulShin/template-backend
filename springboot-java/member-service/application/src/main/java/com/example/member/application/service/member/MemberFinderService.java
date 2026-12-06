package com.example.member.application.service.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.MemberNotFoundException;
import com.example.member.application.port.driven.member.MemberRepository;
import com.example.member.application.port.driving.member.MemberFinder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberFinderService implements MemberFinder {
    private final MemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public Member find(long memberId) {
        return memberRepository.findById(memberId).orElseThrow(MemberNotFoundException::new);
    }
}
