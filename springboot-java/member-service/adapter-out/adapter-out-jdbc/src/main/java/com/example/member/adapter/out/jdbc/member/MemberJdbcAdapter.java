package com.example.member.adapter.out.jdbc.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.port.out.member.MemberRepository;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.util.Assert;

class MemberJdbcAdapter implements MemberRepository {
    private static final String PHONE_NUMBER_UNIQUE_KEY = "uk_members_phone_number";

    private final MemberJdbcRepository repository;

    MemberJdbcAdapter(MemberJdbcRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Member> findById(long id) {
        return repository.findById(id);
    }

    @Override
    public Optional<Member> findByPhoneNumber(PhoneNumber phoneNumber) {
        return repository.findByPhoneNumber(phoneNumber);
    }

    @Override
    public boolean existsByPhoneNumber(PhoneNumber phoneNumber) {
        return repository.existsByPhoneNumber(phoneNumber);
    }

    @Override
    public Member save(Member member) {
        Assert.isNull(member.getId(), "신규 회원만 저장할 수 있습니다.");

        try {
            var saved = repository.save(member);
            return repository.findById(saved.getId()).orElseThrow();
        } catch (DuplicateKeyException ex) {
            var message = ex.getMostSpecificCause().getMessage();
            if (message != null && message.contains(PHONE_NUMBER_UNIQUE_KEY)) {
                throw new DuplicatePhoneNumberException(ex);
            }
            throw ex;
        }
    }
}
