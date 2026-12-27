package com.example.ims.controller;

import com.example.ims.config.SecurityConfig;
import com.example.ims.dto.InspectionGradeCriteriaDto;
import com.example.ims.service.QualityReportService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class InspectionGradeCriteriaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private QualityReportService qualityReportService;

    @Autowired private com.example.ims.repository.UserRepository userRepository;
    @Autowired private com.example.ims.repository.RoleRepository roleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired private com.example.ims.service.PermissionService permissionService;

    /** 권한은 DB 계정의 역할로 확인하므로 품질 담당자·관리자 계정이 있어야 한다. */
    @org.junit.jupiter.api.BeforeEach
    void seedAccounts() {
        if (roleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(jdbc);
        }
        permissionService.invalidateCache();
        account("qa", "ROLE_QUALITY");
        account("admin", "ROLE_ADMIN");
    }

    private void account(String username, String role) {
        if (userRepository.findByUsername(username).isEmpty()) {
            userRepository.save(com.example.ims.entity.User.builder().username(username).password("encoded")
                    .name(username).companyName("더파운더즈").role(role).enabled(true).build());
        }
    }

    @Test
    @DisplayName("GET /api/quality-reports/inspection-grade-criteria - 로그인 사용자는 기준 조회 성공(200)")
    @WithMockUser(username = "sales", roles = {"SALES"})
    void getCriteria_authenticatedSuccess() throws Exception {
        when(qualityReportService.getInspectionGradeCriteria())
                .thenReturn(InspectionGradeCriteriaDto.builder()
                        .lookbackDays(180)
                        .tightenedDefectCount(1)
                        .releaseConsecutivePass(3)
                        .reducedConsecutivePass(5)
                        .build());

        mockMvc.perform(get("/api/quality-reports/inspection-grade-criteria"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lookbackDays").value(180))
                .andExpect(jsonPath("$.reducedConsecutivePass").value(5));
    }

    @Test
    @DisplayName("PUT /api/quality-reports/inspection-grade-criteria - 품질담당자(ROLE_QUALITY)는 기준 수정 성공(200)")
    @WithMockUser(username = "qa", roles = {"QUALITY"})
    void updateCriteria_qualitySuccess() throws Exception {
        InspectionGradeCriteriaDto req = InspectionGradeCriteriaDto.builder()
                .lookbackDays(90)
                .tightenedDefectCount(2)
                .releaseConsecutivePass(2)
                .reducedConsecutivePass(4)
                .build();

        when(qualityReportService.updateInspectionGradeCriteria(any(), anyString())).thenReturn(req);

        mockMvc.perform(put("/api/quality-reports/inspection-grade-criteria").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lookbackDays").value(90))
                .andExpect(jsonPath("$.tightenedDefectCount").value(2));
    }

    @Test
    @DisplayName("PUT /api/quality-reports/inspection-grade-criteria - 제조사(ROLE_MANUFACTURER) 및 일반 영업(ROLE_SALES)은 403 차단")
    @WithMockUser(username = "ko", roles = {"MANUFACTURER"})
    void updateCriteria_manufacturerForbidden() throws Exception {
        InspectionGradeCriteriaDto req = InspectionGradeCriteriaDto.builder()
                .lookbackDays(90)
                .tightenedDefectCount(2)
                .releaseConsecutivePass(2)
                .reducedConsecutivePass(4)
                .build();

        mockMvc.perform(put("/api/quality-reports/inspection-grade-criteria").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PUT /api/quality-reports/inspection-grade-criteria - 논리 오류(간소화 < 해제 기준) 시 400 Bad Request")
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void updateCriteria_invalidLogicBadRequest() throws Exception {
        InspectionGradeCriteriaDto req = InspectionGradeCriteriaDto.builder()
                .lookbackDays(90)
                .tightenedDefectCount(1)
                .releaseConsecutivePass(5)
                .reducedConsecutivePass(3)
                .build();

        when(qualityReportService.updateInspectionGradeCriteria(any(), anyString()))
                .thenThrow(new IllegalArgumentException("간소화 점검 연속 적합 기준은 집중 점검 해제 기준 이상이어야 합니다."));

        mockMvc.perform(put("/api/quality-reports/inspection-grade-criteria").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }
}
