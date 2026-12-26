package com.example.commerce.adapter.out.jdbc.config.datasource;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;

@AutoConfiguration(before = DataSourceAutoConfiguration.class)
@EnableConfigurationProperties(DataSourceConnections.class)
public class DataSourceConfiguration {
    @Bean
    @ConfigurationProperties("spring.datasource.writer.hikari")
    HikariDataSource writerDataSource(DataSourceConnections connections) {
        return createPool("writer", connections.writer());
    }

    @Bean
    @ConfigurationProperties("spring.datasource.reader.hikari")
    HikariDataSource readerDataSource(DataSourceConnections connections) {
        var pool = createPool("reader", connections.reader());
        // reader가 writer와 같은 DB인 환경에서도 트랜잭션 없이 변경하면 실패하게 한다.
        pool.setReadOnly(true);
        return pool;
    }

    /** 트랜잭션의 읽기 전용 여부가 정해진 뒤에 고르도록 첫 쿼리를 실행할 때 연결한다. */
    @Bean
    @Primary
    DataSource dataSource(
            @Qualifier("writerDataSource") DataSource writer, @Qualifier("readerDataSource") DataSource reader) {
        return new LazyConnectionDataSourceProxy(new RoutingDataSource(writer, reader));
    }

    private static HikariDataSource createPool(String name, DataSourceConnections.Connection connection) {
        var pool = new HikariDataSource();
        pool.setPoolName(name);
        pool.setJdbcUrl(connection.url());
        pool.setUsername(connection.username());
        pool.setPassword(connection.password());
        return pool;
    }
}
