package com.example.member.adapter.out.jdbc.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import org.springframework.data.repository.ListCrudRepository;

interface MemberJdbcRepository extends ListCrudRepository<Member, Long> {
    boolean existsByPhoneNumber(PhoneNumber phoneNumber);
}
