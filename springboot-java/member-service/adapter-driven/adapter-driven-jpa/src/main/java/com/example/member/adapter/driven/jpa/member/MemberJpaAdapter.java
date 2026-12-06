package com.example.member.adapter.driven.jpa.member;

import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.port.driven.member.MemberRepository;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

class MemberJpaAdapter implements MemberRepository {
    private final MemberJpaRepository repository;

    MemberJpaAdapter(MemberJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Member> findById(long id) {
        return repository.findById(id).map(MemberJpaEntity::toDomain);
    }

    @Override
    public boolean existsByPhoneNumber(PhoneNumber phoneNumber) {
        return repository.existsByPhoneNumber(phoneNumber.value());
    }

    @Override
    public Member save(Member member) {
        var entity = new MemberJpaEntity(member);
        try {
            return repository.saveAndFlush(entity).toDomain();
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException violation) {
                String key = violation.getConstraintName();
                if ("uk_members_phone_number".equals(key) || "members.uk_members_phone_number".equals(key)) {
                    throw new DuplicatePhoneNumberException(ex);
                }
            }
            throw ex;
        }
    }
}
