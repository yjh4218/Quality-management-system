package com.example.ims;

import com.example.ims.entity.ApprovalDocument;
import com.example.ims.entity.AuditLog;
import com.example.ims.entity.User;
import com.example.ims.repository.ApprovalDocumentRepository;
import com.example.ims.repository.AuditLogRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.ApprovalService;
import com.example.ims.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 작업 묶음 P2 데이터 무결성 테스트 (P2-5 감사로그 HMAC 체인/동시성, P2-7 NCR 권한 통일, P2-8 직무 분리).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class P2DataIntegrityTest {

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    // P2-5: 멀티스레드 동시 저장 시 체인 분기 없음 + DB 직접 변조 시 검증 실패 탐지
    @Test
    void p2_5_auditLogHmacChain_concurrentAppendsValid_andTamperDetected() throws Exception {
        auditLogRepository.deleteAll();

        int threads = 8;
        int perThread = 3;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            final int tid = t;
            futures.add(pool.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < perThread; i++) {
                        auditLogService.log("TEST", (long) (tid * 10 + i), "UPDATE", "tester",
                                1L, "tester", "테스터", "TestCo",
                                "msg-" + tid + "-" + i, "old-" + i, "new-" + i, null);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
            }));
        }
        startLatch.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        Map<String, Object> validResult = auditLogService.verifyChain();
        assertEquals(Boolean.TRUE, validResult.get("valid"), "동시 저장 후 HMAC 체인이 유효해야 합니다: " + validResult);
        assertEquals(threads * perThread, validResult.get("totalChecked"));

        // DB 행 직접 변조 시 검증 실패 확인
        List<AuditLog> all = auditLogRepository.findAllByOrderByIdAsc();
        Long victimId = all.get(all.size() / 2).getId();
        jdbcTemplate.update("UPDATE audit_logs SET description = 'TAMPERED' WHERE id = ?", victimId);

        Map<String, Object> tamperedResult = auditLogService.verifyChain();
        assertEquals(Boolean.FALSE, tamperedResult.get("valid"), "DB 직접 변조 시 체인 검증이 실패해야 합니다.");
        assertEquals(victimId, tamperedResult.get("brokenAtId"));

        // prev_hash 를 비우고 고쳐도 탐지
        jdbcTemplate.update("UPDATE audit_logs SET prev_hash = NULL WHERE id = ?", victimId);
        Map<String, Object> strippedResult = auditLogService.verifyChain();
        assertEquals("PREV_HASH_MISSING", strippedResult.get("reason"));
        assertEquals(victimId, strippedResult.get("brokenAtId"));

        // 처음부터 모두 비워도 체인 시작 ID 를 설정하면 탐지
        jdbcTemplate.update("UPDATE audit_logs SET prev_hash = NULL");
        Long firstId = all.get(0).getId();
        org.springframework.test.util.ReflectionTestUtils.setField(
                auditLogService, "chainStartId", firstId);
        try {
            assertEquals("PREV_HASH_MISSING", auditLogService.verifyChain().get("reason"));
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(
                    auditLogService, "chainStartId", 0L);
        }
    }

    // P2-5: 검증 API 관리자 전용 확인
    @Test
    @WithMockUser(username = "mfr1", roles = {"MANUFACTURER"})
    void p2_5_verifyChainEndpoint_forbiddenForNonAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/logs/verify-chain"))
                .andExpect(status().isForbidden());
    }

    @Autowired private com.example.ims.repository.RoleRepository seedRoleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate seedJdbc;
    @Autowired private com.example.ims.service.PermissionService seedPermissionService;

    @org.junit.jupiter.api.BeforeEach
    void seedRoleCells() {
        if (seedRoleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(seedJdbc);
        }
        seedPermissionService.invalidateCache();
    }

    // P2-7: NCR 권한 표현식 통일 (QUALITY 허용, MANUFACTURER 차단)
    @Test
    @WithMockUser(username = "qc_user", roles = {"QUALITY"})
    void p2_7_ncrAllowsQualityRole() throws Exception {
        if (seedJdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username = 'qc_user'", Integer.class) == 0) {
            seedJdbc.update("INSERT INTO users (username, password, name, role, enabled, locked) "
                    + "VALUES ('qc_user', 'x', 'qc_user', 'ROLE_QUALITY', TRUE, FALSE)");
        }
        int code = mockMvc.perform(get("/api/ncr"))
                .andReturn().getResponse().getStatus();
        assertNotEquals(403, code, "QUALITY 역할은 NCR 조회에 접근할 수 있어야 합니다.");
    }

    @Test
    @WithMockUser(username = "mfr_user", roles = {"MANUFACTURER"})
    void p2_7_ncrDeniesManufacturerRole() throws Exception {
        mockMvc.perform(get("/api/ncr"))
                .andExpect(status().isForbidden());
    }

    // P2-8: 기안자는 본인 문서를 승인할 수 없음 (관리자도 동일)
    @Test
    void p2_8_drafterCannotApproveOwnDocument_evenAsAdmin() {
        UserRepository userRepo = mock(UserRepository.class);
        ApprovalDocumentRepository docRepo = mock(ApprovalDocumentRepository.class);

        User adminDrafter = User.builder()
                .id(99L)
                .username("admin_drafter")
                .role("ROLE_ADMIN")
                .build();
        ApprovalDocument doc = ApprovalDocument.builder()
                .id(500L)
                .submittedBy(adminDrafter)
                .status("PENDING")
                .build();

        when(userRepo.findByUsername("admin_drafter")).thenReturn(Optional.of(adminDrafter));
        when(docRepo.findById(500L)).thenReturn(Optional.of(doc));

        ApprovalService approvalService = mock(ApprovalService.class, CALLS_REAL_METHODS);
        org.springframework.test.util.ReflectionTestUtils.setField(approvalService, "userRepository", userRepo);
        org.springframework.test.util.ReflectionTestUtils.setField(approvalService, "documentRepository", docRepo);

        assertThrows(AccessDeniedException.class,
                () -> approvalService.approve(500L, null, "admin_drafter"),
                "기안자는 관리자라도 본인 상신 문서를 승인할 수 없습니다.");
    }
}
