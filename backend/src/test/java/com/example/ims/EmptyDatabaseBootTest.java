package com.example.ims;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 빈 DB 를 기동 러너까지 포함해 띄우고 관리자 로그인과 재실행 시 값 보존을 확인한다. */
@SpringBootTest(properties = "ADMIN_INITIAL_PASSWORD=Boot-Test-Only-1!")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:empty_boot_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class EmptyDatabaseBootTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private com.example.ims.service.SystemInitializationService initializationService;
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.ims.service.RegulatoryCrawlerService regulatoryCrawlerService;

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    @Test
    @DisplayName("빈 DB 기동 후 관리자 로그인, 재기동 시 비밀번호·부서장 해제 보존")
    void bootLoginAndRestart() throws Exception {
        assertThat(count("approval_templates")).isEqualTo(7);
        assertThat(count("department_roles")).isEqualTo(16);

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .param("username", "admin").param("password", "Boot-Test-Only-1!"))
                .andExpect(status().isOk());

        String changed = passwordEncoder.encode("Changed-By-Admin-2!");
        jdbc.update("UPDATE users SET password = ? WHERE username = 'admin'", changed);
        jdbc.update("UPDATE department_roles SET is_active = FALSE");

        initializationService.seedAndRepairData("Boot-Test-Only-1!");

        assertThat(jdbc.queryForObject("SELECT password FROM users WHERE username = 'admin'", String.class))
                .isEqualTo(changed);
        assertThat(count("department_roles")).isEqualTo(16);
        assertThat(count("approval_templates")).isEqualTo(7);
    }
}
