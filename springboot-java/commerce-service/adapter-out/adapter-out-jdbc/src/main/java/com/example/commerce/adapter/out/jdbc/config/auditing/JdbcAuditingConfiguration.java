package com.example.commerce.adapter.out.jdbc.config.auditing;

import java.time.Instant;
import java.util.Optional;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;

@AutoConfiguration
@EnableJdbcAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class JdbcAuditingConfiguration {
    /** 기본 제공자는 서버 시간대의 현재 시각을 쓰므로, 시간대와 관계없는 {@link Instant}를 준다. */
    @Bean
    DateTimeProvider auditingDateTimeProvider() {
        return () -> Optional.of(Instant.now());
    }
}
