package com.example.ims;

import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.CoaRequestLogRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.WmsInboundRepository;
import com.example.ims.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class Phase1SecurityRegressionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private WmsInboundRepository inboundRepository;
    @Autowired private CoaRequestLogRepository coaRequestLogRepository;

    @MockBean private EmailService emailService;

    @BeforeEach
    void setUp() {
        when(emailService.sendCustomEmail(anyString(), anyString(), anyString())).thenReturn(true);

        userRepository.findByUsername("ko_phase1").orElseGet(() -> userRepository.save(
                User.builder()
                        .username("ko_phase1")
                        .password("encoded")
                        .name("제조사담당자")
                        .email("qa-test@kolmar.co.kr")
                        .companyName("한국콜마")
                        .role("ROLE_MANUFACTURER")
                        .enabled(true)
                        .build()
        ));

        // 품목 조회는 요청자 계정을 확인한다
        userRepository.findByUsername("admin").orElseGet(() -> userRepository.save(
                User.builder().username("admin").password("encoded").name("관리자")
                        .companyName("더파운더즈").role("ROLE_ADMIN").enabled(true).build()));

        inboundRepository.save(WmsInbound.builder()
                .grnNumber("GRN-COA-TEST-01")
                .inboundDate(LocalDateTime.now())
                .itemCode("COA-ITEM-01")
                .productName("COA 테스트 크림")
                .lotNumber("LOT-COA-01")
                .manufacturer("한국콜마")
                .quantity(100)
                .build());
    }

    @Test
    @DisplayName("POST /api/quality/request-coa는 read-only 트랜잭션 오류 없이 CoaRequestLog를 배치 저장하고 200 OK를 반환한다")
    void requestCoaSavesLogsWithoutReadOnlyError() throws Exception {
        String today = LocalDate.now().toString();
        String payload = String.format(
                "{\"startDate\":\"%s\",\"endDate\":\"%s\",\"customEmails\":{\"한국콜마\":\"qa-test@kolmar.co.kr\"}}",
                today, today
        );

        mockMvc.perform(post("/api/quality/request-coa").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(user("admin").roles("ADMIN"))
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failureCount").value(0))
                .andExpect(jsonPath("$.savedLogCount").value(1));

        List<CoaRequestLog> logs = coaRequestLogRepository.findAll();
        assertThat(logs).anyMatch(l -> "COA-ITEM-01".equals(l.getItemCode()) && "qa-test@kolmar.co.kr".equals(l.getRecipientEmail()));
    }

    @Test
    @DisplayName("ROLE_MANUFACTURER는 /api/approvals/unread-counts에서 403 대신 0 카운트를 받고, /api/approvals는 403 차단된다")
    void manufacturerUnreadCountsReturnsZeroAndApprovalsForbidden() throws Exception {
        var koUser = user("ko_phase1").roles("MANUFACTURER");

        mockMvc.perform(get("/api/approvals/unread-counts").with(koUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.TOTAL").value(0));

        mockMvc.perform(get("/api/approvals?tab=PENDING").with(koUser))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/products/master/NON-EXISTENT 호출 시 400 예외 대신 200 OK 빈 응답을 반환한다")
    void loadNonExistentMasterProductReturns200Empty() throws Exception {
        mockMvc.perform(get("/api/products/master/NON-EXISTENT-CODE-999")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }
}
