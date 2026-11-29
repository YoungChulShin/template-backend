package com.example.member.application.port.driven.member;

import com.example.member.application.domain.member.Member;
import java.util.ArrayList;
import java.util.List;

public final class FakeMemberRepository implements MemberRepository {
    private final Member saveResult;
    private final List<Member> saveRequests = new ArrayList<>();

    public FakeMemberRepository(Member saveResult) {
        this.saveResult = saveResult;
    }

    @Override
    public Member save(Member member) {
        saveRequests.add(member);
        return saveResult;
    }

    public List<Member> saveRequests() {
        return List.copyOf(saveRequests);
    }
}
