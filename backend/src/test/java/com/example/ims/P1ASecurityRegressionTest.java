package com.example.ims;

import com.example.ims.config.CustomAuthenticationFailureHandler;
import com.example.ims.config.PreflightBypassFilter;
import com.example.ims.config.RateLimitFilter;
import com.example.ims.controller.InternalDebugController;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.AnnouncementService;
import com.example.ims.service.CsvValidationService;
import com.example.ims.service.DocumentRequestService;
import com.example.ims.service.DynamicMenuService;
import com.example.ims.service.MailCategoryService;
import com.example.ims.service.MailTemplateService;
import com.example.ims.service.OfficialRecordPolicyService;
import com.example.ims.service.SystemInitializationService;
import com.example.ims.service.SystemSettingService;
import com.example.ims.dto.UserRecipientDto;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 작업 묶음 P1-A 보안·무결성 회귀 테스트.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class P1ASecurityRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SystemSettingService systemSettingService;

    // P1-1: GET ?_method=DELETE 는 절대 메서드를 변경하지 않아야 하며 필터 기본값이 꺼져 있어야 한다.
    @Test
    void p1_1_getWithMethodDeleteOverride_mustNotOverrideAndDefaultDisabled() throws Exception {
        ConditionalOnProperty annotation = PreflightBypassFilter.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(annotation);
        assertFalse(annotation.matchIfMissing(), "PreflightBypassFilter 는 matchIfMissing=false 여야 합니다.");

        PreflightBypassFilter filter = new PreflightBypassFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/claims/1");
        req.setParameter("_method", "DELETE");
        MockHttpServletResponse res = new MockHttpServletResponse();

        AtomicReference<String> seenMethod = new AtomicReference<>();
        FilterChain chain = (r, s) -> seenMethod.set(((HttpServletRequest) r).getMethod());
        filter.doFilter(req, res, chain);

        assertEquals("GET", seenMethod.get(), "GET 요청은 _method=DELETE 로 오버라이드되면 안 됩니다.");
    }

    // P1-3: evil.hf.space / evil.pages.dev / 임의 출처는 거부되고 Origin 이 반사되지 않아야 한다.
    @Test
    void p1_3_untrustedOriginsRejectedWithoutReflection() throws Exception {
        List<String> evilOrigins = List.of(
                "https://evil.hf.space",
                "https://evil.pages.dev",
                "https://evil.example.com",
                "http://evil-localhost.com"
        );
        for (String origin : evilOrigins) {
            mockMvc.perform(options("/api/claims")
                            .header("Origin", origin)
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

            mockMvc.perform(post("/api/claims")
                            .header("Origin", origin)
                            .contentType("application/json")
                            .content("{}"))
                    .andExpect(status().isForbidden());
        }
    }

    // P1-4: admin 계정도 5회 실패 시 잠겨야 하며, 임의 X-Forwarded-For 로 속도 제한을 우회할 수 없어야 한다.
    @Test
    void p1_4_adminLocksAfterFailures_andXffDoesNotBypassRateLimit() throws Exception {
        UserRepository mockUserRepo = mock(UserRepository.class);
        User admin = User.builder()
                .username("admin")
                .password("$2a$10$dummyhashedvaluefortest")
                .role("ROLE_ADMIN")
                .enabled(true)
                .locked(false)
                .failedAttempts(0)
                .build();
        when(mockUserRepo.findByUsername("admin")).thenReturn(Optional.of(admin));

        CustomAuthenticationFailureHandler handler = new CustomAuthenticationFailureHandler(mockUserRepo);
        ReflectionTestUtils.setField(handler, "maxIpFailures", 100);

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.10");
            req.setParameter("username", "admin");
            MockHttpServletResponse res = new MockHttpServletResponse();
            handler.onAuthenticationFailure(req, res, new BadCredentialsException("bad"));
        }
        assertTrue(admin.isLocked(), "admin 계정도 5회 실패 후 잠겨야 합니다.");
        assertEquals(5, admin.getFailedAttempts());

        RateLimitFilter rateLimitFilter = new RateLimitFilter();
        ReflectionTestUtils.setField(rateLimitFilter, "loginLimit", 5);
        int tooManyCount = 0;
        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.20");
            req.addHeader("X-Forwarded-For", "198.51.100." + (i + 1));
            MockHttpServletResponse res = new MockHttpServletResponse();
            rateLimitFilter.doFilter(req, res, new MockFilterChain());
            if (res.getStatus() == 429) {
                tooManyCount++;
            }
        }
        assertTrue(tooManyCount > 0, "X-Forwarded-For 를 매번 바꿔도 속도 제한(429)이 적용되어야 합니다.");
    }

    // P1-5: 일반 사용자는 시스템 설정 단건 조회 403, 관리자는 민감 키 마스킹 응답.
    @Test
    @WithMockUser(username = "mfr1", roles = {"MANUFACTURER"})
    void p1_5_singleSetting_forbiddenForManufacturer() throws Exception {
        mockMvc.perform(get("/api/system-settings/RESEND_API_KEY"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "qc1", roles = {"QUALITY"})
    void p1_5_singleSetting_forbiddenForQuality() throws Exception {
        mockMvc.perform(get("/api/system-settings/RESEND_API_KEY"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void p1_5_singleSetting_maskedForAdmin() throws Exception {
        when(systemSettingService.getSettingValue("RESEND_API_KEY")).thenReturn("dummy-api-value-12345");
        mockMvc.perform(get("/api/system-settings/RESEND_API_KEY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settingValue").value("********"));
    }

    // P1-6: force-repair 는 GET 이 아니라 POST 여야 하며 기존 admin 비밀번호를 절대 덮어쓰지 않아야 한다.
    @Test
    void p1_6_forceRepairIsPostOnlyAndDoesNotResetAdminPassword() throws Exception {
        Method forceRepairMethod = InternalDebugController.class.getMethod("forceRepair");
        assertNull(forceRepairMethod.getAnnotation(GetMapping.class), "force-repair 는 GET 매핑이면 안 됩니다.");
        assertNotNull(forceRepairMethod.getAnnotation(PostMapping.class), "force-repair 는 POST 매핑이어야 합니다.");

        UserRepository mockUserRepo = mock(UserRepository.class);
        PasswordEncoder mockEncoder = mock(PasswordEncoder.class);
        User existingAdmin = User.builder()
                .username("admin")
                .password("$2a$10$existingencodedpassword")
                .name("Admin")
                .companyName("TestCo")
                .role("ROLE_ADMIN")
                .enabled(true)
                .locked(false)
                .failedAttempts(0)
                .build();
        when(mockUserRepo.findByUsername("admin")).thenReturn(Optional.of(existingAdmin));

        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        SystemInitializationService initService = createInitService(mockUserRepo, mockEncoder, env);

        ReflectionTestUtils.invokeMethod(initService, "repairAdminAccount", (String) null);
        assertEquals("$2a$10$existingencodedpassword", existingAdmin.getPassword(),
                "force-repair/repairAdminAccount(null) 시 기존 admin 비밀번호가 변경되면 안 됩니다.");
        verify(mockEncoder, never()).encode(any());
    }

    // P1-7: 시드 계정 생성은 환경변수 미설정 시 생략되고 prod 프로파일에서는 절대 실행되지 않아야 한다.
    @Test
    void p1_7_seedTestUsers_skippedInProdAndWhenEnvMissing() {
        UserRepository mockUserRepo = mock(UserRepository.class);
        PasswordEncoder mockEncoder = mock(PasswordEncoder.class);

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        SystemInitializationService prodService = createInitService(mockUserRepo, mockEncoder, prodEnv);
        ReflectionTestUtils.invokeMethod(prodService, "seedTestUsers");
        verify(mockUserRepo, never()).save(any());

        MockEnvironment localEnv = new MockEnvironment();
        localEnv.setActiveProfiles("local");
        SystemInitializationService localService = createInitService(mockUserRepo, mockEncoder, localEnv);
        ReflectionTestUtils.invokeMethod(localService, "seedTestUsers");
        verify(mockUserRepo, never()).save(any());
    }

    // P1-12: 비로그인 /api/guides, /api/admin/system/health 차단, /actuator/health 공개, 제조사 메일템플릿 403, 수신자 마스킹.
    @Test
    void p1_12_unauthenticatedGuidesAndAdminHealthBlocked_actuatorHealthAllowed() throws Exception {
        mockMvc.perform(get("/api/guides"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/system/health"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "mfr1", roles = {"MANUFACTURER"})
    void p1_12_mailTemplatesForbiddenForManufacturer() throws Exception {
        mockMvc.perform(get("/api/mail-templates"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/mail-templates/active"))
                .andExpect(status().isForbidden());
    }

    @Test
    void p1_12_announcementRecipientsMaskedForManufacturer() {
        UserRepository userRepo = mock(UserRepository.class);
        ManufacturerRepository mfrRepo = mock(ManufacturerRepository.class);
        User mfrCaller = User.builder()
                .username("mfr_user")
                .role("ROLE_MANUFACTURER")
                .companyName("테스트제조사")
                .build();
        User colleague = User.builder()
                .id(2L)
                .username("colleague")
                .name("홍길동")
                .email("sampleuser@example.com")
                .companyName("테스트제조사")
                .role("ROLE_MANUFACTURER")
                .enabled(true)
                .build();
        when(userRepo.findByUsername("mfr_user")).thenReturn(Optional.of(mfrCaller));
        when(userRepo.findByEnabledTrueAndEmailIsNotNull()).thenReturn(List.of(colleague));
        when(mfrRepo.findByActiveTrueAndDeletedFalse()).thenReturn(List.of());

        AnnouncementService svc = new AnnouncementService(
                null, userRepo, null, null, mfrRepo, null, null
        );
        List<UserRecipientDto> results = svc.searchRecipients("", null, true, "mfr_user");
        assertEquals(1, results.size());
        assertNotEquals("홍길동", results.get(0).getName(), "제조사 조회 시 이름은 마스킹되어야 합니다.");
        assertNotEquals("sampleuser@example.com", results.get(0).getEmail(), "제조사 조회 시 이메일은 마스킹되어야 합니다.");
        assertTrue(results.get(0).getName().contains("*"));
        assertTrue(results.get(0).getEmail().contains("*"));
    }

    @Test
    @WithMockUser(username = "mfr_user", roles = {"MANUFACTURER"})
    void p1_12_dynamicMenuScreens_forbiddenForManufacturer() throws Exception {
        mockMvc.perform(get("/api/dynamic/menus/screens"))
                .andExpect(status().isForbidden());
    }

    private SystemInitializationService createInitService(UserRepository userRepo, PasswordEncoder encoder, MockEnvironment env) {
        return new SystemInitializationService(
                mock(JdbcTemplate.class),
                userRepo,
                encoder,
                env,
                mock(MailCategoryService.class),
                mock(MailTemplateService.class),
                null,
                mock(DocumentRequestService.class),
                null,
                null,
                mock(TransactionTemplate.class),
                mock(OfficialRecordPolicyService.class),
                mock(CsvValidationService.class),
                null,
                null,
                null,
                null,
                null
        );
    }
}
