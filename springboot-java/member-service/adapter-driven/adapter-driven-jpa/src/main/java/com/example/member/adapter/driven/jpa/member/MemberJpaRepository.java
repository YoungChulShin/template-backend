package com.example.member.adapter.driven.jpa.member;

import org.springframework.data.jpa.repository.JpaRepository;

interface MemberJpaRepository extends JpaRepository<MemberJpaEntity, Long> {
    boolean existsByPhoneNumber(String phoneNumber);
}
