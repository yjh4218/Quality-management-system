package com.example.ims.sync;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class DataSyncDownSequenceTest {

    @Test
    @DisplayName("동기화로 id 를 직접 넣은 뒤에도 다음 입력이 충돌하지 않는다")
    void identityRestartsAfterImportedIds() {
        JdbcTemplate h2 = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:sync_seq;DB_CLOSE_DELAY=-1;MODE=PostgreSQL", "sa", ""));
        h2.execute("CREATE TABLE sample (id SERIAL PRIMARY KEY, name VARCHAR(10))");
        h2.update("INSERT INTO sample (id, name) VALUES (50, 'remote')");

        new DataSyncDownService(h2, mock(JdbcTemplate.class)).repairSequences();
        h2.update("INSERT INTO sample (name) VALUES ('local')");

        assertThat(h2.queryForObject("SELECT id FROM sample WHERE name = 'local'", Long.class)).isEqualTo(51L);
    }
}
