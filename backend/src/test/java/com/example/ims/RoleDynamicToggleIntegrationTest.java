package com.example.ims;

import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.RoleRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class RoleDynamicToggleIntegrationTest {

    @Autowired private com.example.ims.service.PermissionService permissionService;
    @Autowired private org.springframework.cache.CacheManager cacheManager;


    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private Role respSalesRole;
    private String originalAllowedMenus;

    @BeforeEach
    void setUp() {
        ReferenceRoleSeed.apply(jdbcTemplate);
        permissionService.invalidateCache();
        cacheManager.getCache("roles").clear();

        respSalesRole = roleRepository.findByRoleKey("ROLE_RESPONSIBLE_SALES")
                .orElseThrow();
        originalAllowedMenus = respSalesRole.getAllowedMenus();

        userRepository.save(User.builder()
                .username("admin_rbac")
                .password("encoded")
                .name("Admin")
                .companyName("더파운더즈")
                .role("ROLE_ADMIN")
                .enabled(true)
                .build());

        userRepository.save(User.builder()
                .username("sales_rbac")
                .password("encoded")
                .name("RespSales")
                .companyName("더파운더즈")
                .role("ROLE_RESPONSIBLE_SALES")
                .enabled(true)
                .build());

        userRepository.save(User.builder()
                .username("quality_rbac")
                .password("encoded")
                .name("Quality")
                .companyName("더파운더즈")
                .role("ROLE_QUALITY")
                .enabled(true)
                .build());

        userRepository.save(User.builder()
                .username("user_rbac")
                .password("encoded")
                .name("User")
                .companyName("더파운더즈")
                .role("ROLE_USER")
                .enabled(true)
                .build());
    }

    @Test
    @DisplayName("ROLE_RESPONSIBLE_SALES는 기본 전자결재(일반)·포장재 권한을 보유하고, 권한 관리 OFF 시 즉시 403 차단되며 Admin 전용 결재 설정은 항상 403")
    void responsibleSalesDynamicApprovalAndPackagingToggle() throws Exception {
        var adminUser = user("admin_rbac").roles("ADMIN");
        var salesUser = user("sales_rbac").roles("RESPONSIBLE_SALES");
        var qualityUser = user("quality_rbac").roles("QUALITY");
        var normalUser = user("user_rbac").roles("USER");

        // 0. ROLE_QUALITY 결재 회귀 없음(200 OK), ROLE_USER 비인가 차단(403)
        mockMvc.perform(get("/api/approvals?tab=PENDING").with(qualityUser))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/approvals?tab=PENDING").with(normalUser))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/master-data/templates").with(normalUser))
                .andExpect(status().isForbidden());

        // 1. 기본 상태: 일반 결재·공간비율·포장템플릿 조회 200 OK, 관리자 결재 설정은 403
        mockMvc.perform(get("/api/approvals?tab=PENDING").with(salesUser))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/space-ratio/rules").with(salesUser))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/master-data/templates").with(salesUser))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/packaging-specs/product-bom-summary").with(salesUser))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/approval-doc-types").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(salesUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TEST\",\"name\":\"Test\"}"))
                .andExpect(status().isForbidden());

        // 2. 관리자가 RoleManagement API로 전자결재·포장재(및 품목) 권한 회수(OFF)
        Role revokePayload = Role.builder()
                .roleKey("ROLE_RESPONSIBLE_SALES")
                .displayName(respSalesRole.getDisplayName())
                .description(respSalesRole.getDescription())
                .isSystemRole(true)
                .allowedMenus("{\"dashboard\":[\"VIEW\"]}")
                .allowedPermissions(respSalesRole.getAllowedPermissions())
                .build();

        mockMvc.perform(put("/api/admin/roles/" + respSalesRole.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(adminUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(revokePayload)))
                .andExpect(status().isOk());

        // 3. 회수 즉시 403 Forbidden 차단
        mockMvc.perform(get("/api/approvals?tab=PENDING").with(salesUser))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/space-ratio/rules").with(salesUser))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/master-data/templates").with(salesUser))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/packaging-specs/product-bom-summary").with(salesUser))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/master-data/templates").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(salesUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/space-ratio/rules/1").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(salesUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // 4. 관리자가 권한 복원(ON) -> 다시 200 OK
        Role restorePayload = Role.builder()
                .roleKey("ROLE_RESPONSIBLE_SALES")
                .displayName(respSalesRole.getDisplayName())
                .description(respSalesRole.getDescription())
                .isSystemRole(true)
                .allowedMenus(originalAllowedMenus)
                .allowedPermissions(respSalesRole.getAllowedPermissions())
                .build();

        mockMvc.perform(put("/api/admin/roles/" + respSalesRole.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(adminUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(restorePayload)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/approvals?tab=PENDING").with(salesUser))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/space-ratio/rules").with(salesUser))
                .andExpect(status().isOk());
    }
}
