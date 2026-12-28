package com.example.member.application.port.out.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class FakeMemberRepository implements MemberRepository {
    private final Member saveResult;
    private final List<Member> saveRequests = new ArrayList<>();

    public FakeMemberRepository(Member saveResult) {
        this.saveResult = saveResult;
    }

    @Override
    public Optional<Member> findById(long id) {
        return Optional.ofNullable(saveResult)
                .filter(member -> !saveRequests.isEmpty() && Objects.equals(member.getId(), id));
    }

    @Override
    public Optional<Member> findByPhoneNumber(PhoneNumber phoneNumber) {
        return Optional.ofNullable(saveResult)
                .filter(member ->
                        !saveRequests.isEmpty() && member.getPhoneNumber().equals(phoneNumber));
    }

    @Override
    public boolean existsByPhoneNumber(PhoneNumber phoneNumber) {
        return saveRequests.stream().anyMatch(member -> member.getPhoneNumber().equals(phoneNumber));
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
