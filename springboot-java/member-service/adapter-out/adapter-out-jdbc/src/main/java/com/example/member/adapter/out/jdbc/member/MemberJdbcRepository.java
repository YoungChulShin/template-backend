package com.example.member.adapter.out.jdbc.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import java.util.Optional;
import org.springframework.data.repository.ListCrudRepository;

interface MemberJdbcRepository extends ListCrudRepository<Member, Long> {
    Optional<Member> findByPhoneNumber(PhoneNumber phoneNumber);

    boolean existsByPhoneNumber(PhoneNumber phoneNumber);
}
