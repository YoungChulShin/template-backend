package com.example.member.adapter.driven.jpa.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.port.driven.member.MemberRepository;

class MemberJpaAdapter implements MemberRepository {
    private final MemberJpaRepository repository;

    MemberJpaAdapter(MemberJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Member save(Member member) {
        var entity = new MemberJpaEntity(member);
        var saved = repository.saveAndFlush(entity);

        return saved.toDomain();
    }
}
