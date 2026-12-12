package com.example.member.adapter.out.jpa.member;

import org.springframework.data.jpa.repository.JpaRepository;

interface MemberJpaRepository extends JpaRepository<MemberJpaEntity, Long> {
    boolean existsByPhoneNumber(String phoneNumber);
}
