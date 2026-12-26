package com.example.commerce.adapter.out.jdbc.config.datasource;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

@ConfigurationProperties("spring.datasource")
record DataSourceConnections(Connection writer, Connection reader) {
    DataSourceConnections {
        Assert.notNull(writer, "spring.datasource.writer 설정은 필수입니다.");
        Assert.notNull(reader, "spring.datasource.reader 설정은 필수입니다.");
    }

    record Connection(String url, String username, String password) {
        Connection {
            Assert.hasText(url, "DB 접속 주소(url)는 필수입니다.");
        }
    }
}
