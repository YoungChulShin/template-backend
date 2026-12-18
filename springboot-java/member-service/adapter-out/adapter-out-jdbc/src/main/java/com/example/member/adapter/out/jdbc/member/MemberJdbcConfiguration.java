package com.example.member.adapter.out.jdbc.member;

import com.example.member.application.port.out.member.MemberRepository;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

@AutoConfiguration(before = DataJdbcRepositoriesAutoConfiguration.class)
@EnableJdbcRepositories(basePackageClasses = MemberJdbcRepository.class)
public class MemberJdbcConfiguration {
    @Bean
    JdbcCustomConversions jdbcCustomConversions() {
        return new JdbcCustomConversions(List.of(
                new InstantConverters.InstantToLocalDateTime(),
                new InstantConverters.LocalDateTimeToInstant(),
                new PhoneNumberConverters.PhoneNumberToString(),
                new PhoneNumberConverters.StringToPhoneNumber()));
    }

    @Bean
    MemberRepository memberRepository(MemberJdbcRepository repository) {
        return new MemberJdbcAdapter(repository);
    }
}
