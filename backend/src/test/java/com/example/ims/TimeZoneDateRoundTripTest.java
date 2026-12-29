package com.example.ims;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Date;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** 날짜를 저장하고 다시 읽어도 같아야 한다. JVM 을 UTC 로 띄워도 통과해야 한다. */
@SpringBootTest
@ActiveProfiles("ci")
class TimeZoneDateRoundTripTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void localDateIsUnchangedAfterRoundTrip() {
        LocalDate date = LocalDate.of(2026, 3, 2);
        jdbc.execute("create table if not exists tz_probe(d date)");
        jdbc.update("insert into tz_probe values (?)", Date.valueOf(date));

        assertThat(jdbc.queryForObject("select d from tz_probe", Date.class).toLocalDate()).isEqualTo(date);
    }
}
