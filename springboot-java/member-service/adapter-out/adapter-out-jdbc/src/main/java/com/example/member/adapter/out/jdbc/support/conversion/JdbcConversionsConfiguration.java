package com.example.member.adapter.out.jdbc.support.conversion;

import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;

@AutoConfiguration(before = DataJdbcRepositoriesAutoConfiguration.class)
public class JdbcConversionsConfiguration {
    @Bean
    JdbcCustomConversions jdbcCustomConversions() {
        return new JdbcCustomConversions(List.of(
                new InstantConverters.InstantToLocalDateTime(),
                new InstantConverters.LocalDateTimeToInstant(),
                new PhoneNumberConverters.PhoneNumberToString(),
                new PhoneNumberConverters.StringToPhoneNumber()));
    }
}
