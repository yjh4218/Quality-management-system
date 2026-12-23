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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 빈 DB 를 기동 러너까지 포함해 띄우고 관리자 로그인과 재실행 시 값 보존을 확인한다. */
@SpringBootTest(properties = "ADMIN_INITIAL_PASSWORD=Boot-Test-Only-1!")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:empty_boot_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        // PostgreSQL 전체 테스트에서 환경변수가 덮지 않도록 H2 접속 정보를 모두 고정한다.
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "com.example.ims.util.SystemStartupRunner.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class EmptyDatabaseBootTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private com.example.ims.service.SystemInitializationService initializationService;
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.ims.service.RegulatoryCrawlerService regulatoryCrawlerService;

    @Autowired private com.example.ims.repository.UserRepository userRepository;
    @Autowired private org.springframework.security.core.userdetails.UserDetailsService userDetailsService;

    @Test
    @DisplayName("2-8: 품질 담당은 NCR·CAPA 메뉴와 조회 API, 취소 승인에 필요한 ROLE_QUALITY 를 가진다")
    void qualityUserSeesNcrAndCapa() throws Exception {
        userRepository.save(com.example.ims.entity.User.builder()
                .username("qa-boot").password(passwordEncoder.encode("Quality-Test-Only-1!")).name("품질 테스트")
                .role("ROLE_QUALITY").companyName("더파운더즈").enabled(true).locked(false).build());
        var quality = userDetailsService.loadUserByUsername("qa-boot");

        assertThat(quality.getAuthorities()).extracting(Object::toString)
                .contains("ROLE_QUALITY", "MENU_NCRMANAGEMENT_VIEW", "MENU_CAPAMANAGEMENT_VIEW");
        mockMvc.perform(get("/api/auth/me").with(user(quality)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("ncrManagement"),
                        org.hamcrest.Matchers.containsString("capaManagement"))));
        mockMvc.perform(get("/api/ncr").with(user(quality))).andExpect(status().isOk());
        mockMvc.perform(get("/api/capa").with(user(quality))).andExpect(status().isOk());
    }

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
