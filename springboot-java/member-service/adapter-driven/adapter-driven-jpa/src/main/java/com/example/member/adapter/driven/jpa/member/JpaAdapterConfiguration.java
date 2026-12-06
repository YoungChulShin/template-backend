package com.example.member.adapter.driven.jpa.member;

import com.example.member.application.port.driven.member.MemberRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@AutoConfiguration(before = DataJpaRepositoriesAutoConfiguration.class)
@EntityScan(basePackageClasses = MemberJpaEntity.class)
@EnableJpaRepositories(basePackageClasses = MemberJpaRepository.class)
public class JpaAdapterConfiguration {
    @Bean
    MemberRepository memberRepository(MemberJpaRepository repository) {
        return new MemberJpaAdapter(repository);
    }
}
