package com.example.ims.controller;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class RecipientSearchIsolationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private com.example.ims.repository.RoleRepository roleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired private com.example.ims.service.PermissionService permissionService;

    @org.junit.jupiter.api.BeforeEach
    void seedRoles() {
        if (roleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(jdbc);
        }
        permissionService.invalidateCache();
    }

    @Test
    @DisplayName("users와 manufacturers 통합/중복제거 및 manufacturerName 필터링 검증")
    void mergeAndFilterByManufacturer() throws Exception {
        userRepository.save(User.builder()
                .username("quality_internal_test")
                .password("encoded")
                .name("김품질")
                .email("quality.test@hq.com")
                .companyName("HQ(본사)")
                .department("품질관리팀")
                .position("매니저")
                .role("ROLE_QUALITY")
                .enabled(true)
                .build());

        userRepository.save(User.builder()
                .username("mfr_a_user")
                .password("encoded")
                .name("박에이")
                .email("a.contact@alpha.com")
                .companyName("알파제조사")
                .department("QA팀")
                .position("대리")
                .role("ROLE_MANUFACTURER")
                .enabled(true)
                .build());

        manufacturerRepository.save(Manufacturer.builder()
                .name("알파제조사")
                .contactPerson("박에이")
                .email("a.contact@alpha.com, a.backup@alpha.com")
                .department("생산팀")
                .active(true)
                .deleted(false)
                .build());

        manufacturerRepository.save(Manufacturer.builder()
                .name("베타제조사")
                .contactPerson("이베타")
                .email("b.contact@beta.com")
                .active(true)
                .deleted(false)
                .build());

        // 1. manufacturerName=알파제조사 필터 시 알파제조사만 반환 + 중복 이메일 a.contact@alpha.com은 1건으로 병합
        mockMvc.perform(get("/api/announcements/search-recipients")
                        .param("manufacturerName", "알파제조사")
                        .with(user("quality_internal_test").roles("QUALITY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].email", hasItem("a.contact@alpha.com")))
                .andExpect(jsonPath("$[*].email", hasItem("a.backup@alpha.com")))
                .andExpect(jsonPath("$[*].companyName", everyItem(is("알파제조사"))));

        // 2. includeAll=true 조회 시 사내+타사 모두 포함되며 중복 제거
        mockMvc.perform(get("/api/announcements/search-recipients")
                        .param("includeAll", "true")
                        .with(user("quality_internal_test").roles("QUALITY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem("quality.test@hq.com")))
                .andExpect(jsonPath("$[*].email", hasItem("a.contact@alpha.com")))
                .andExpect(jsonPath("$[*].email", hasItem("b.contact@beta.com")));
    }

    @Test
    @DisplayName("ROLE_MANUFACTURER 계정은 타사 manufacturerName/includeAll 요청 시에도 본인 소속 회사만 조회")
    void manufacturerHorizontalIsolation() throws Exception {
        userRepository.save(User.builder()
                .username("mfr_alpha_isolated")
                .password("encoded")
                .name("알파담당자")
                .email("alpha.user@alpha.com")
                .companyName("알파제조사")
                .role("ROLE_MANUFACTURER")
                .enabled(true)
                .build());

        manufacturerRepository.save(Manufacturer.builder()
                .name("베타제조사")
                .contactPerson("이베타")
                .email("secret.beta@beta.com")
                .active(true)
                .deleted(false)
                .build());

        mockMvc.perform(get("/api/announcements/search-recipients")
                        .param("manufacturerName", "베타제조사")
                        .param("includeAll", "true")
                        .with(user("mfr_alpha_isolated").roles("MANUFACTURER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem("alp***@alpha.com")))
                .andExpect(jsonPath("$[*].email", not(hasItem("alpha.user@alpha.com"))))
                .andExpect(jsonPath("$[*].email", not(hasItem("secret.beta@beta.com"))))
                .andExpect(jsonPath("$[*].companyName", everyItem(is("알파제조사"))));
    }
}
