package com.example.commerce.adapter.out.jdbc.config.datasource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = DataSourceConfigurationTest.Context.class)
@DisplayName("writer와 reader 연결 분리")
class DataSourceConfigurationTest {
    @Container
    private static final MySQLContainer writer = new MySQLContainer("mysql:8.4").withDatabaseName("writer");

    @Container
    private static final MySQLContainer reader = new MySQLContainer("mysql:8.4").withDatabaseName("reader");

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void configureDataSources(DynamicPropertyRegistry properties) {
        register(properties, "writer", writer);
        register(properties, "reader", reader);
    }

    private static void register(DynamicPropertyRegistry properties, String name, MySQLContainer mysql) {
        properties.add("spring.datasource." + name + ".url", mysql::getJdbcUrl);
        properties.add("spring.datasource." + name + ".username", mysql::getUsername);
        properties.add("spring.datasource." + name + ".password", mysql::getPassword);
    }

    @Test
    @DisplayName("변경 트랜잭션은 writer, 읽기 전용 트랜잭션은 reader에 연결한다")
    void connectsByTransactionType() {
        assertThat(inTransaction(false, this::connectedDatabase)).isEqualTo("writer");
        assertThat(inTransaction(true, this::connectedDatabase)).isEqualTo("reader");
    }

    @Test
    @DisplayName("변경 트랜잭션 안에서 부른 읽기 전용 조회는 writer에서 읽는다")
    void readsFromWriterInsideWriteTransaction() {
        var database = inTransaction(false, () -> inTransaction(true, this::connectedDatabase));

        assertThat(database).isEqualTo("writer");
    }

    @Test
    @DisplayName("트랜잭션이 없으면 reader에 연결하고, 변경하면 실패한다")
    void connectsToReaderWithoutTransaction() {
        assertThat(connectedDatabase()).isEqualTo("reader");

        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(() -> jdbc.sql("CREATE TABLE writes (id BIGINT)").update());
    }

    private <T> T inTransaction(boolean readOnly, Supplier<T> action) {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setReadOnly(readOnly);

        return transaction.execute(status -> action.get());
    }

    private String connectedDatabase() {
        return jdbc.sql("SELECT DATABASE()").query(String.class).single();
    }

    @ImportAutoConfiguration({
        DataSourceConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class,
        JdbcClientAutoConfiguration.class
    })
    static class Context {}
}
