package com.example.member.adapter.out.jdbc.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.testsupport.MySqlContainerTest;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원 테이블 마이그레이션")
class MemberSchemaMigrationTest extends MySqlContainerTest {
    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                .load()
                .migrate();
    }

    @Test
    @DisplayName("같은 휴대폰 번호로 두 번째 회원을 저장하면 유일 제약이 적용된다")
    void rejectsDuplicatePhoneNumber() throws SQLException {
        var insert = "INSERT INTO members (name, phone_number, gender, registered_at, created_at, updated_at) "
                + "VALUES ('김민수', '01012345678', 'MALE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))";

        try (var connection =
                        DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                var statement = connection.createStatement()) {
            assertThat(statement.executeUpdate(insert)).isOne();
            assertThatExceptionOfType(SQLException.class)
                    .isThrownBy(() -> statement.executeUpdate(insert))
                    .withMessageContaining("uk_members_phone_number");
        }
    }

    @Test
    @DisplayName("회원 식별자와 모든 가입 정보, 생성·수정 시각 컬럼은 필수다")
    void requiresAllMemberColumns() throws SQLException {
        var query = """
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'members' AND is_nullable = 'NO'
                ORDER BY ordinal_position
                """;

        try (var connection =
                        DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                var statement = connection.createStatement();
                var result = statement.executeQuery(query)) {
            var columns = new ArrayList<String>();
            while (result.next()) {
                columns.add(result.getString(1));
            }
            assertThat(columns)
                    .containsExactlyInAnyOrder(
                            "id", "name", "phone_number", "gender", "registered_at", "created_at", "updated_at");
        }
    }
}
